"""Free-body replay. Animation commands affect only internal relative coordinates."""
import xml.etree.ElementTree as ET
from contextlib import contextmanager
from collections import Counter
import mujoco as mj
import numpy as np


TICK=.05
REFERENCE_FRICTION=.6


def vector(values):
    return " ".join(format(float(v),".12g") for v in values)


def quaternion(matrix):
    q=np.empty(4)
    mj.mju_mat2Quat(q,np.ascontiguousarray(matrix).reshape(9))
    return q


class Assembly:
    def __init__(self,recording,removed,gravity,substeps=40,response=.004):
        self.steps=recording.steps
        self.substeps=substeps
        root,links=recording.assembly(removed)
        spring=vector((response,1.))
        scene=ET.Element("mujoco")
        ET.SubElement(scene,"option",timestep=str(TICK/substeps),gravity=vector((0,-gravity/TICK**2,0)),
                      integrator="implicitfast",cone="elliptic")
        world=ET.SubElement(scene,"worldbody")
        # The floor alone collides with the samples. Game meshes have overlapping internal boxes.
        ET.SubElement(world,"geom",type="plane",size="0 0 .1",quat="1 -1 0 0",
                      contype="1",conaffinity="2",solref=".008 1")
        base=ET.SubElement(world,"body",pos=vector(root.centers[0]-[0,recording.floor,0]))
        ET.SubElement(base,"freejoint")
        motion=[]
        boxes=[]
        self.animated=[]
        self.channels={}
        for segment,offset,rotation,moving in links:
            pos=offset[0]
            node=base
            if moving:
                first=7+7*len(self.animated)
                self.channels[segment.key]=slice(first,first+7)
                self.animated.append(segment.key)
                node=ET.SubElement(base,"body",pos=vector(pos))
                for axis in np.eye(3):
                    ET.SubElement(node,"joint",type="slide",axis=vector(axis),springdamper=spring)
                ET.SubElement(node,"joint",type="ball",springdamper=spring)
                motion.extend([offset-pos,np.asarray([quaternion(r) for r in rotation])])
            for solid in segment.solids:
                tag="g"+str(len(boxes))
                boxes.append(segment.key)
                ET.SubElement(node,"geom",name=tag,type="box",density="1",size=vector(solid.half),
                              pos=vector(solid.offset if moving else pos+solid.offset),
                              quat=vector(quaternion(solid.axes)),contype="2",conaffinity="1",solref=".008 1")
        self.model=mj.MjModel.from_xml_string(ET.tostring(scene,encoding="unicode"))
        self.sources={self.model.geom("g"+str(i)).id:k for i,k in enumerate(boxes)}
        # qpos[0:7] is the unconstrained world transform and is never driven.
        self.targets=np.tile(self.model.qpos0,(recording.steps*2,1))
        if motion:
            self.targets[:,7:]=np.concatenate(motion,axis=1)
        self.rest=self.model.qpos0.copy()

    def advance(self,d,steps,observe=None):
        if observe is None:
            mj.mj_step(self.model,d,nstep=steps)
            return
        for _ in range(steps):
            mj.mj_step(self.model,d)
            observe(d)

    def apply(self,d,target,observe=None):
        model=self.model
        velocity=np.empty(model.nv)
        mj.mj_differentiatePos(model,velocity,TICK,model.qpos_spring,target)
        if np.any(velocity[:6]):
            raise RuntimeError("external actuator")
        for _ in range(self.substeps):
            mj.mj_integratePos(model,model.qpos_spring,velocity,model.opt.timestep)
            self.advance(d,1,observe)
        model.qpos_spring[7:]=target[7:]

    def tick(self,d,target,observe=None):
        if target is None:
            self.model.qpos_spring[:]=self.rest
            self.advance(d,self.substeps,observe)
        else:
            self.apply(d,target,observe)

    def reactions(self,d):
        """Active floor contacts in world coordinates. Position is valid for this solver state."""
        model=self.model
        force=np.empty(6)
        for index in range(d.ncon):
            c=d.contact[index]
            mj.mj_contactForce(model,d,index,force)
            if force[0]<=0:
                continue
            a,b=map(int,c.geom)
            if a!=0 and b!=0:
                raise RuntimeError("internal contact")
            frame=c.frame.reshape(3,3)
            reaction=(1 if a==0 else -1)*(force[:3]@frame)
            yield self.sources[max(a,b)],c.pos,reaction

    def signals(self,d):
        normal=Counter()
        forward=Counter()
        for key,_,reaction in self.reactions(d):
            normal[key]+=float(reaction[1])
            forward[key]+=float(reaction[2])
        return normal,forward

    @contextmanager
    def _surface_override(self,keys,changes):
        ids=[i for i,key in self.sources.items() if key in keys]
        if not ids:
            raise ValueError("no matching surfaces")
        saved=[(column,column[ids].copy()) for column,_ in changes]
        try:
            for column,value in changes:
                column[ids]=value
            yield
        finally:
            for column,values in saved:
                column[ids]=values

    def frictionless(self,keys):
        """Remove only the selected sources' tangential constraints for the duration of an experiment."""
        m=self.model
        return self._surface_override(keys,[(m.geom_priority,m.geom_priority[0]+1),
                                            (m.geom_condim,1),(m.geom_friction[:,0],0)])

    def without_contact(self,keys):
        """Probe a missing floor response without removing mass or changing joint commands."""
        m=self.model
        return self._surface_override(keys,[(m.geom_contype,0),(m.geom_conaffinity,0)])

    def surface(self,friction):
        self.model.geom_condim[:]=3 if friction else 1
        self.model.geom_friction[:,0]=friction

    def settle(self,entry,friction):
        model=self.model
        self.surface(friction)
        model.qpos_spring[:]=self.rest
        d=mj.MjData(model)
        d.qvel[2]=entry/TICK
        mj.mj_forward(model,d)
        initial=d.subtree_com[1].copy()
        mj.mj_step(model,d,nstep=60*self.substeps)
        mj.mj_forward(model,d)
        if np.any(d.warning.number) or not np.isfinite(d.qpos).all():
            raise ValueError("unstable settling")
        loads,_=self.signals(d)
        return d,dict(drop=(initial-d.subtree_com[1]).tolist(),center=d.subtree_com[1].tolist(),
                      up=d.xmat[1].reshape(3,3)[1].tolist(),loads=dict(loads),
                      residualSpeed=float(np.linalg.norm(d.qvel[:3])*TICK))

    def snapshot(self,d):
        spec=mj.mjtState.mjSTATE_INTEGRATION
        state=np.empty(mj.mj_stateSize(self.model,spec))
        mj.mj_getState(self.model,d,state,spec)
        return state,self.model.qpos_spring.copy()

    def restore(self,snapshot):
        # No extra forward solve mid-action. Preserve the solver's warm start exactly.
        state,spring=snapshot
        self.model.qpos_spring[:]=spring
        d=mj.MjData(self.model)
        mj.mj_setState(self.model,d,state,mj.mjtState.mjSTATE_INTEGRATION)
        return d

    def sample(self,d):
        """Read exact end-of-step coordinates without advancing or warming the live solver."""
        detached=self.restore(self.snapshot(d))
        mj.mj_forward(self.model,detached)
        mj.mj_subtreeVel(self.model,detached)
        return detached

    def fork(self,initial):
        """Branch at a neutral boundary without resetting inertia."""
        state,_=self.snapshot(initial)
        d=self.restore((state,self.rest))
        mj.mj_forward(self.model,d)
        return d

    def play(self,initial,mode,neutral=()):
        model=self.model
        d=self.fork(initial)
        start=initial.subtree_com[1].copy()
        order=range(self.steps) if mode=="idle" else range(self.steps,2*self.steps)
        positions=[]
        normals=[]
        active=Counter()
        grounded=0
        loads=Counter()
        positive=Counter()
        negative=Counter()
        for i in order:
            target=self.targets[i]
            if neutral:
                target=target.copy()
                for key in neutral:
                    channel=self.channels[key]
                    target[channel]=self.targets[i%self.steps,channel]
            self.apply(d,target)
            normals.append(d.xmat[1].reshape(3,3)[1].tolist())
            positions.append((d.subtree_com[1]-start).tolist())
            weight,push=self.signals(d)
            grounded+=bool(weight)
            loads.update(weight)
            active.update(weight.keys())
            for k,v in push.items():
                if v>0: positive[k]+=v
                if v<0: negative[k]-=v
        # Compare after returning the relative joints to their starting shape and coasting.
        self.apply(d,self.rest)
        mj.mj_step(model,d,nstep=40*self.substeps)
        mj.mj_forward(model,d)
        if np.any(d.warning.number) or not np.isfinite(d.qpos).all():
            raise ValueError("unstable integration")
        return dict(trace=positions,normals=normals,end=(d.subtree_com[1]-start).tolist(),grounded=grounded,
                    contacts=dict(active),
                    up=d.xmat[1].reshape(3,3)[1].tolist(),loads=dict(loads),
                    positive=dict(positive),negative=dict(negative))
