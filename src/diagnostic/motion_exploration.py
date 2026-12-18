"""Separate proposing joint programs from physical forecasts and final action selection."""
import mujoco as mj
import numpy as np
from infer import EPSILON


class Exploration:
    def __init__(self,search,sensor):
        self.search=search
        self.sensor=sensor

    def sample(self,start,seed):
        return list(self.search.repertoire.propose(start,self.search.window,self.search.draws,
                                                   np.random.default_rng(seed)))

    def geometry(self,program):
        # Static kinematics only. No simulation, goal, floor response or future state.
        model=self.search.a.model
        state=mj.MjData(model)
        state.qpos[:]=program[-1]
        mj.mj_fwdPosition(model,state)
        points,_=self.sensor.points(state)
        return (points*self.sensor.scale).ravel()

    def spread(self,start,seed):
        base=self.sample(start,seed)
        if len(base)==1:
            return base
        fixed=base[:-self.search.draws]
        fresh=base[-self.search.draws:]+self.sample(start,[*seed,1])[-self.search.draws:]
        vectors=np.array([self.geometry(p) for p in fresh])
        nearest=np.full(len(fresh),np.inf)
        def include(v):
            delta=vectors-v
            np.minimum(nearest,np.einsum("ij,ij->i",delta,delta),out=nearest)
        for p in fixed:
            include(self.geometry(p))
        chosen=[]
        for _ in range(self.search.draws):
            index=int(np.argmax(nearest))
            chosen.append(fresh[index])
            include(vectors[index])
            nearest[index]=-np.inf
        return fixed+chosen

    def substitute(self,programs,nominee):
        # Reserve at most one exploration slot. A redundant proposal costs no slot.
        if nominee is None or len(programs)==1 or any(
                np.allclose(nominee,p,atol=EPSILON,rtol=0) for p in programs):
            return programs
        return [*programs[:-1],nominee]
