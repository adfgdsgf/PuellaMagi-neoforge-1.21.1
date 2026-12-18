"""Independent commands from matched physical states, without a desired animation trace."""
import json
from hashlib import sha256
import numpy as np
from contact_trace import ContactTrace
from pose_dynamics import REFERENCE_FRICTION
from contact_trial import MOTION, ROOT, load, Recording
from intent_trial import instrument, parallel
from motion_repertoire import Repertoire
from motion_goal import MotionSearch, Request, Motion
from horizon_trial import WINDOW
from timing_walk import inputs as captures
from group_trial import FULL

OUT=ROOT/"goal-trials"
DRAWS=6
SEGMENTS=2
BRANCHES=("continue","reverse","stop")
SEED=0


def tasks():
    for label,item in captures():
        candidates=tuple(item[3])
        for condition,removed in (("intact",()),("single",candidates[:1]),("absent",candidates)):
            yield label+"-"+condition,item,condition,removed


def ordered():
    def work(task):
        _,item,_,_=task
        tag=f"{item[1]}-{item[2]}"
        return sum(sum(r["independent"]["seconds"]) for r in load(tag,FULL)["levels"])
    return sorted(tasks(),key=work,reverse=True)


def digest(values):
    return sha256(np.ascontiguousarray(values,dtype=float).tobytes()).hexdigest()


class Experiment:
    def __init__(self,task,refine):
        _,(_,label,run,_,body),_,removed=task
        self.recording=Recording(load(label,MOTION/f"run-{run}"))
        a=instrument(self.recording,removed,body["gravity"],refine)
        self.a=a
        initial,self.settled=a.settle(0,REFERENCE_FRICTION)
        self.initial=a.snapshot(initial)
        self.repertoire=Repertoire(a,self.recording)
        self.search=MotionSearch(a,self.repertoire,WINDOW,DRAWS)
        self.speed=body["velocity"][0]

    def execute(self,snapshot,choice,request,forced=None):
        a=self.a
        state=a.restore(snapshot)
        index=choice.select(request) if forced is None else forced
        option=choice.options[index]
        trace=ContactTrace(a,self.recording)
        samples=[]
        for target in option.program:
            trace.tick(state,target)
            s=Motion.read(a,state)
            samples.append(dict(center=s.center.tolist(),step=s.step.tolist(),up=s.vertical.tolist()))
        if not np.array_equal([s["center"] for s in samples],option.centers):
            raise ValueError("forecast and execution diverged")
        return a.snapshot(state),dict(index=index,hash=digest(option.program),samples=samples,
                contacts=trace.frames,request=request.velocity.tolist(),
                forecast=digest([o.program for o in choice.options]),
                costs=choice.costs(request))

    def respond(self,state,goal,seed,start=None,passive=False):
        steps=[]
        for j in range(SEGMENTS):
            choice=start if not j and start is not None else self.search.evaluate(
                self.a.restore(state),[seed,SEGMENTS+j],passive=passive)
            state,step=self.execute(state,choice,goal,forced=0 if passive else None)
            steps.append(step)
        return steps

    def run(self,axis=(0.,1.),seed=SEED):
        request=Request(self.speed*np.array(axis))
        state=self.initial
        prefix=[]
        for i in range(SEGMENTS):
            choice=self.search.evaluate(self.a.restore(state),[seed,i])
            state,step=self.execute(state,choice,request)
            prefix.append(step)
        # No position, velocity, phase or spring reset at the fork. All goals see the same options.
        start=self.search.evaluate(self.a.restore(state),[seed,SEGMENTS])
        branches={}
        for name,scale in zip(BRANCHES,(1.,-1.,0.),strict=True):
            branches[name]=self.respond(state,Request(request.velocity*scale),seed,start)
        # Passive alternative: hold the last relative command. No active steering.
        passive=self.respond(state,Request(np.zeros(2)),seed,start,passive=True)
        return dict(settled=self.settled,groups=self.repertoire.geometry.groups,
                    substeps=self.a.substeps,speed=self.speed,axis=list(axis),
                    prefix=prefix,branches=branches,passive=passive)


def measure(task):
    tag,item,condition,removed=task
    levels=[Experiment(task,n).run() for n in (1,2)]
    record=dict(kind=item[0],condition=condition,removed=removed,levels=levels)
    (OUT/(tag+".json")).write_text(json.dumps(record,allow_nan=False),encoding="utf8")
    return tag,[len(r["groups"]) for r in levels]


if __name__=="__main__":
    OUT.mkdir(exist_ok=True)
    parallel(measure,ordered())
