"""Generate goal-blind alternatives solely from recorded relative pose tracks."""
import numpy as np
import mujoco as mj
from infer import EPSILON


def rigid_groups(assembly,recording,keys=None):
    # Preserve rigid attachments, e.g. armor moving with a segment. No semantic keys.
    def fixed(a,b):
        inv=a.rotations.swapaxes(-1,-2)
        offset=np.einsum("nij,nj->ni",inv,b.centers-a.centers)
        return (np.max(np.abs(offset-offset[0]))<=EPSILON and
                np.max(np.abs(inv@b.rotations-np.eye(3)))<=EPSILON)

    groups=[]
    if keys is None:
        keys=dict.fromkeys(assembly.sources.values())
    for key in sorted(keys,key=lambda k:tuple(recording.segments[k].centers[0])):
        for peers in groups:
            if all(fixed(recording.segments[key],recording.segments[p]) for p in peers):
                peers.append(key)
                break
        else:
            groups.append([key])
    return groups


def channels(assembly,recording):
    n=assembly.steps
    live={k for k,ch in assembly.channels.items()
          if np.max(np.abs(assembly.targets[n:,ch]-assembly.targets[:n,ch]))>EPSILON}
    return [g for g in rigid_groups(assembly,recording,assembly.channels) if live.intersection(g)]


class JointGeometry:
    """Hold rigid attachments together, with no assumptions about action order."""
    def __init__(self,assembly,recording,groups):
        self.assembly=assembly
        self.groups=groups
        self.clusters=[]
        for group in self.groups:
            if len(group)>1:
                # Interpolate one frame per rigid attachment, never stretch the geometry between links.
                links=[recording.segments[k] for k in group]
                centers=np.array([p.centers[0] for p in links])
                weights=np.array([p.volume for p in links])
                weights/=weights.sum()
                offsets=centers-weights@centers
                self.clusters.append(([assembly.channels[k] for k in group],offsets,weights))

    def interpolate(self,initial,frame,weight,rates=None):
        """Move only along recorded joint paths. Rigid attachments share their rotation center."""
        a=self.assembly
        velocities=np.empty(a.model.nv)
        out=initial.copy()
        mj.mj_differentiatePos(a.model,velocities,1.,initial,frame)
        if rates is not None:
            velocities*=rates
        mj.mj_integratePos(a.model,out,velocities,weight)
        for links,offsets,masses in self.clusters:
            rotation=np.empty(9)
            attitude=out[links[0]][3:]
            mj.mju_quat2Mat(rotation,attitude)
            center=masses@np.array([out[link][:3] for link in links])
            # Rebuild all targets about their shared center; do not propagate per-box capture noise.
            shifts=center+offsets@(rotation.reshape(3,3)-np.eye(3)).T
            for channel,shift in zip(links,shifts):
                out[channel][:3]=shift
                out[channel][3:]=attitude
        return out


class MotionPath(JointGeometry):
    def __init__(self,assembly,recording):
        super().__init__(assembly,recording,channels(assembly,recording))
        self.period=assembly.steps//4
        self.duration=self.period//2

    def control(self,index,i):
        return self.commands[index][i] if i<self.duration else None

    def play(self,state,index,observe=None,*,tick=None):
        a=self.assembly
        d=a.fork(state)
        start=d.subtree_com[1].copy()
        up=d.xmat[1].reshape(3,3)[1].copy()
        trace=[]
        orientation=[]
        contacts=set()
        grounded=0
        advance=a.tick if tick is None else tick
        for i in range(self.period):
            active=i<self.duration
            control=self.control(index,i)
            advance(d,control,observe)
            trace.append(d.subtree_com[1].copy())
            orientation.append(d.xmat[1].reshape(3,3)[1].copy())
            if active:
                loads,_=a.signals(d)
                contacts.update(loads)
                grounded+=bool(loads)
        mj.mj_forward(a.model,d)
        if np.any(d.warning.number) or not np.isfinite(d.qpos).all():
            raise ValueError("unstable integration")
        end=d.subtree_com[1].copy()
        drift=np.max(np.linalg.norm(trace[-self.period//4:]-end,axis=1))
        normals=np.array(orientation)
        return d,dict(delta=(end-start).tolist(),drift=float(drift),contacts=sorted(contacts),
                      grounded=grounded,minUp=float(np.min(normals@up)),up=orientation[-1].tolist(),
                      minVertical=float(np.min(normals[:,1])),maxVertical=float(np.max(normals[:,1])))


class RecordedPath(MotionPath):
    """Continue the captured input unchanged after the adjustable window."""
    def __init__(self,assembly,recording):
        super().__init__(assembly,recording)
        self.commands=[assembly.targets[assembly.steps:assembly.steps+self.period]]

    def control(self,index,i):
        return self.commands[index][i]


class MotionSpace(MotionPath):
    def __init__(self,assembly,recording,seed=0):
        super().__init__(assembly,recording)
        self.commands=[np.tile(assembly.rest,(self.period,1))]
        self.families=["rest"]
        self.synchronous=[0]
        if not self.groups:
            return
        last=assembly.steps-self.duration
        rng=np.random.default_rng(seed)
        # Same phase or independent phase, with the same range, amplitude and time budget.
        for repetition in range(2):
            aligned={}
            for family in ("together","coordinated"):
                if family=="coordinated" and len(self.groups)==1:
                    continue
                for start in np.linspace(0,last,4,dtype=int):
                    starts=np.full(len(self.groups),start)
                    if family=="coordinated":
                        starts[1:]=rng.integers(0,last+1,len(starts)-1)
                    for step in (1,-1):
                        if family=="together":
                            aligned[start,step]=len(self.commands)
                        self.synchronous.append(aligned[start,step])
                        self.commands.append(self.compile(starts,step,1/(repetition+1)))
                        self.families.append(family)

    def compile(self,starts,step,gain):
        a=self.assembly
        program=self.commands[0].copy()
        for i in range(self.duration):
            frame=a.rest.copy()
            for group,start in zip(self.groups,starts,strict=True):
                source=a.steps+start+(i if step>0 else self.duration-1-i)
                for key in group:
                    ch=a.channels[key]
                    frame[ch]=a.targets[source,ch]
            # Smooth endpoints at rest. The root's free joint is never a target.
            weight=gain*np.sin(np.pi*(i+1)/self.duration)**2
            program[i]=self.interpolate(a.rest,frame,weight)
        if not np.all(program[:,:7]==a.rest[:7]):
            raise RuntimeError("root motion is not a control")
        return program
