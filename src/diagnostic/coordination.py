"""Select observed responses by a requested displacement. No model or anatomy data."""
import numpy as np


def axes(state):
    return state.xmat[1].reshape(3,3).copy()


def cost(world,residual,goal):
    # All terms are distances: planar error, vertical shift and unsettled motion.
    return float(np.linalg.norm(goal-world[[0,2]])+abs(world[1])+residual)


class Coordinator:
    def __init__(self,rotation,responses,allowed=None):
        self.responses={i:(rotation.T@r["delta"],r["drift"])
                        for i,r in enumerate(responses)
                        if r["minUp"]>0 and (allowed is None or i in allowed)}
        self.rest=0

    def choose(self,rotation,goal):
        if not np.any(goal):
            return self.rest
        def estimate(i):
            local,residual=self.responses[i]
            return cost(rotation@local,residual,goal)
        return min(self.responses,key=estimate,default=self.rest)

    def observe(self,index,before,response):
        if index not in self.responses:
            return
        if response["minUp"]<=0:
            del self.responses[index]
        else:
            self.responses[index]=(before.T@response["delta"],response["drift"])

    def execute(self,space,state,goal,forced=None,update=True,tick=None):
        before=axes(state)
        index=self.choose(before,goal) if forced is None else forced
        state,outcome=space.play(state,index,tick=tick)
        if update:
            self.observe(index,before,outcome)
        return state,dict(command=index,family=space.families[index],**outcome)


def follow(space,initial,responses,directions,together=False,forced=None,update=True):
    allowed={i for i,name in enumerate(space.families) if name!="coordinated"} if together else None
    policy=Coordinator(axes(initial),responses,allowed)
    state=initial
    records=[]
    for j,direction in enumerate(directions):
        command=None if forced is None else forced[j]
        state,outcome=policy.execute(space,state,direction,command,update)
        records.append(outcome)
    return records
