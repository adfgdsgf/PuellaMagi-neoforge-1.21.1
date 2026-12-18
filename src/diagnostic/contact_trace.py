"""Sample floor reactions without changing the motion or naming anatomical roles."""
from dataclasses import dataclass, field
import mujoco as mj
import numpy as np
from pose_dynamics import TICK
from motion_space import rigid_groups


@dataclass
class Patch:
    impulse: np.ndarray = field(default_factory=lambda:np.zeros(3))
    moment: np.ndarray = field(default_factory=lambda:np.zeros(2))

    def add(self,point,impulse):
        self.impulse+=impulse
        self.moment+=point[::2]*impulse[1]

    def summary(self):
        return dict(load=float(self.impulse[1]),push=self.impulse[::2].tolist(),
                    center=(self.moment/self.impulse[1]).tolist())


class Interval:
    """One game tick. Integrate reactions per unit mass in blocks/tick at solver resolution."""
    def __init__(self,assembly,source):
        self.assembly=assembly
        self.source=source
        self.scale=TICK*assembly.model.opt.timestep/assembly.model.body_subtreemass[1]
        self.patches={}
        self.unloaded=0
        self.samples=0

    def __call__(self,state):
        self.samples+=1
        loaded=False
        for key,point,force in self.assembly.reactions(state):
            group=self.source[key]
            if group not in self.patches:
                self.patches[group]=Patch()
            self.patches[group].add(point,force*self.scale)
            loaded=True
        self.unloaded+=not loaded

    def result(self):
        assert self.samples==self.assembly.substeps
        return dict(unloaded=self.unloaded,patches={k:p.summary() for k,p in self.patches.items()})


def velocity(assembly,d):
    # Refresh derived data on a detached branch only.
    mj.mj_forward(assembly.model,d)
    mj.mj_subtreeVel(assembly.model,d)
    return d.subtree_linvel[1].copy()*TICK


class ContactTrace:
    def __init__(self,assembly,recording,advance=None):
        self.advance=assembly.tick if advance is None else advance
        self.a=assembly
        self.groups={"+".join(g):g for g in rigid_groups(assembly,recording)}
        self.source={key:name for name,group in self.groups.items() for key in group}
        self.frames=[]
        self.checkpoints=[]

    def tick(self,state,target,observe=None):
        interval=Interval(self.a,self.source)
        self.checkpoints.append((self.a.snapshot(state),target))
        def sample(d):
            interval(d)
            observe(d)
        self.advance(state,target,interval if observe is None else sample)
        self.frames.append(interval.result())

    def branch(self,index,group,intervention=None):
        """Paired local intervention. A second dry run must reproduce the sampled reactions."""
        a=self.a
        snapshot,target=self.checkpoints[index]
        initial=velocity(a,a.restore(snapshot))

        def run():
            d=a.restore(snapshot)
            interval=Interval(a,self.source)
            a.tick(d,target,interval)
            result=interval.result()
            final=velocity(a,d)
            if np.any(d.warning.number) or not np.isfinite(final).all():
                raise ValueError("unstable contact replay")
            return result,final-initial

        dry,dv=run()
        if dry!=self.frames[index]:
            raise RuntimeError("replay changed the contact trace")
        change=a.frictionless if intervention is None else intervention
        with change(self.groups[group]):
            free,changed=run()
        return dict(tick=index,group=group,free=free,initial=initial.tolist(),
                    dv=dv.tolist(),slipDv=changed.tolist())


def contact_effect(trace,i,key):
    """Suppress one new contact on its first loaded tick and the preceding unloaded control."""
    if not 0<i<len(trace.frames) or key in trace.frames[i-1]["patches"]:
        raise ValueError("expected an onset preceded by an unloaded tick")
    remove=trace.a.without_contact
    absent=trace.branch(i-1,key,remove)
    check=absent["dv"]==absent["slipDv"] and absent["free"]==trace.frames[i-1]
    release=trace.branch(i,key,remove)
    if key in release["free"]["patches"]:
        raise ValueError("contact mask failed")
    # Stop here. Restoring collisions after penetration could create an impulse.
    return dict(tick=i,group=key,check=check,load=trace.frames[i]["patches"][key]["load"],
                delta=np.subtract(release["dv"],release["slipDv"]).tolist(),
                incoming=release["initial"],
                outgoing=np.add(release["initial"],release["dv"]).tolist(),
                unsupported=np.add(release["initial"],release["slipDv"]).tolist())
