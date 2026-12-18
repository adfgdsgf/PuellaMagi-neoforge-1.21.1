"""Finite-horizon ranking of the same causal group proposals."""
import numpy as np
from group_timing import GroupTiming


class HorizonTiming(GroupTiming):
    """Vary the first command only. Later commands follow the nominal clock until replanned."""
    def __init__(self,clock,reference,sensor,horizon,commit=False):
        super().__init__(clock,reference,sensor,independent=True)
        if horizon<1:
            raise ValueError("empty planning horizon")
        self.horizon=horizon
        self.commit=commit
        self.resume=0
        self.decisions=[]

    def choose(self,i,state):
        if i<self.resume:
            return 0.
        return super().choose(i,state)

    def rank(self,errors,forecast):
        i=forecast.tick
        stop=self.clock.active-1 if self.commit else len(self.reference)
        steps=min(self.horizon,stop-i)
        paths={}
        for phase,first in errors.items():
            costs=[float(first@first)]
            costs.extend(float(e@e) for e in forecast.continuation(phase,steps))
            paths[phase]=costs
        immediate=super().rank(errors,forecast)
        chosen=min(paths,key=lambda t:sum(paths[t]))
        if self.commit:
            self.resume=i+steps
        self.decisions.append(dict(tick=i,steps=steps,immediate=self.clock.phases(immediate),
                                   chosen=self.clock.phases(chosen),
                                   immediateErrors=np.sqrt(paths[immediate]).tolist(),
                                   chosenErrors=np.sqrt(paths[chosen]).tolist()))
        return chosen
