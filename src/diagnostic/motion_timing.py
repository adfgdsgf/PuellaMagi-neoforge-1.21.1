"""Causal retiming of an existing joint sequence, independent of anatomy and disturbances."""
from dataclasses import dataclass
import numpy as np
from pose_dynamics import TICK


@dataclass(frozen=True)
class Motion:
    center: np.ndarray
    step: np.ndarray
    vertical: np.ndarray
    measured: np.ndarray

    @classmethod
    def read(cls,assembly,state,sensor=None):
        sample=assembly.sample(state)
        center=sample.subtree_com[1].copy()
        step=sample.subtree_linvel[1]*TICK
        measured=np.concatenate((center,step)) if sensor is None else sensor(sample)
        return cls(center,step,sample.xmat[1].reshape(3,3)[1].copy(),measured)

    def difference(self,other):
        # Both quantities are lengths. No axis, contact identity or orientation enters the objective.
        return np.concatenate((self.center-other.center,self.step-other.step))


class Clock:
    """An offset samples a neighboring pose. Monotone even between opposite extremes."""
    limit=.5

    def __init__(self,space,index):
        self.space=space
        self.index=index
        self.program=space.commands[index]
        self.active=space.duration

    def movable(self,i):
        return 0<=i<self.active-1

    def at(self,i,offset=0.):
        if offset==0.:
            return self.space.control(self.index,i)
        if not self.movable(i) or abs(offset)>self.limit:
            raise ValueError("outside the action clock")
        neighbor=i+(1 if offset>0 else -1)
        adjacent=self.program[neighbor] if neighbor>=0 else self.space.assembly.rest
        return self.space.interpolate(self.program[i],adjacent,abs(offset))


class Forecast:
    """Branch from one solver state. Exogenous test events are never part of the planner."""
    def __init__(self,planner,tick,state):
        self.planner=planner
        self.tick=tick
        self.assembly=planner.clock.space.assembly
        self.initial=self.assembly.snapshot(state)
        self.branches={}

    def advance(self,state,i,phase,observe=None):
        a=self.assembly
        a.tick(state,self.planner.clock.at(i,phase),observe)
        self.planner.predictions+=1
        target=self.planner.reference[i]
        error=Motion.read(a,state,self.planner.sensor).measured-target.measured
        if np.any(state.warning.number) or not np.all(np.isfinite(error)):
            raise ValueError("unstable forecast")
        return error

    def __call__(self,phase):
        branch=self.assembly.restore(self.initial)
        error=self.advance(branch,self.tick,phase)
        self.branches[phase]=self.assembly.snapshot(branch)
        return error

    def continuation(self,phase,steps):
        branch=self.assembly.restore(self.branches[phase])
        for i in range(self.tick+1,self.tick+steps):
            yield self.advance(branch,i,0.)


class Retiming:
    """One-step shooting from the last observed state, with no access to the test schedule."""
    def __init__(self,clock,reference,sensor=None):
        self.sensor=sensor
        self.clock=clock
        self.reference=reference
        self.predictions=0

    def choose(self,i,state):
        if not self.clock.movable(i):
            return 0.
        forecast=Forecast(self,i,state)
        try:
            regular=forecast(0.)
            if not np.any(regular):
                return 0.
            return self.select(regular,forecast)
        finally:
            # mjData is private to each forecast. Spring targets belong to the shared model.
            forecast.assembly.model.qpos_spring[:]=forecast.initial[1]

    def select(self,regular,residual):
        scores={0.:float(regular@regular)}
        for bound in (-self.clock.limit,self.clock.limit):
            extreme=residual(bound)
            scores[bound]=float(extreme@extreme)
            # Project onto each measured response segment. Check the actual nonlinear result.
            slope=extreme-regular
            norm=float(slope@slope)
            if norm:
                weight=-float(slope@regular)/norm
                if 0.<weight<1.:
                    trial=bound*weight
                    error=residual(trial)
                    scores[trial]=float(error@error)
        return min(scores,key=scores.get)
