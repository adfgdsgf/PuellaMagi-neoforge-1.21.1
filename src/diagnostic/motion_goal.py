"""Select a short motion by its realized displacement and momentum. No animation reference."""
from dataclasses import dataclass
import numpy as np
from motion_timing import Motion


@dataclass(frozen=True)
class Request:
    velocity: np.ndarray

    def error(self,start,centers,steps):
        # All terms are in blocks. Compare displacement and current velocity over one tick.
        elapsed=np.arange(1,len(centers)+1)[:,None]
        position=centers[:,::2]-start[::2]-elapsed*self.velocity
        velocity=steps[:,::2]-self.velocity
        return float(np.mean(np.sum(position**2+velocity**2,axis=1)))


@dataclass
class Response:
    program: np.ndarray
    centers: np.ndarray
    steps: np.ndarray
    variation: float = 0.


class Choice:
    def __init__(self,start,options):
        self.start=start
        self.options=options

    def costs(self,request):
        return [request.error(self.start,m.centers,m.steps)+m.variation for m in self.options]

    def select(self,request):
        return int(np.argmin(self.costs(request)))


class MotionSearch:
    def __init__(self,assembly,repertoire,window,draws):
        self.a=assembly
        self.repertoire=repertoire
        self.window=window
        self.draws=draws

    def evaluate(self,state,seed,*,passive=False):
        a=self.a
        start=a.snapshot(state)
        programs=self.repertoire.propose(start[1],self.window,self.draws,np.random.default_rng(seed))
        return self.forecast(state,[next(programs)] if passive else programs)

    def forecast(self,state,programs,*,motion=None):
        a=self.a
        start=a.snapshot(state)
        current=Motion.read(a,state,motion)
        options=[]
        try:
            for program in programs:
                branch=a.restore(start)
                samples=[]
                for target in program:
                    a.tick(branch,target)
                    samples.append(Motion.read(a,branch,motion))
                if np.any(branch.warning.number) or not np.isfinite(branch.qpos).all():
                    raise ValueError("unstable motion forecast")
                variation=0.
                if motion is not None:
                    changes=np.diff([s.measured for s in [current,*samples]],axis=0)
                    variation=float(np.mean(np.sum(changes**2,axis=1)))
                options.append(Response(program,np.array([s.center for s in samples]),
                                        np.array([s.step for s in samples]),variation))
            return Choice(current.center,options)
        finally:
            a.model.qpos_spring[:]=start[1]
