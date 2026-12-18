"""Do isolated changes in traction affect the next choice through ordinary outcome feedback?"""
from copy import deepcopy
import json
from contextlib import nullcontext
import numpy as np
from coordination import Coordinator, axes, cost
from contact_trial import tasks, reviewed, ROOT, load, parallel
from intent_paths import source, sequence, AXES

FEEDBACK=ROOT/"contact-feedback"


class Slip:
    def __init__(self,assembly,group,when):
        self.assembly=assembly
        self.keys=group.split("+")
        self.remaining=when

    def tick(self,state,target,observe):
        a=self.assembly
        with a.frictionless(self.keys) if self.remaining==0 else nullcontext():
            a.tick(state,target,observe)
        self.remaining-=1


def observe(route,probes,refine):
    subject,axis,sign=route
    library,space,state,_=source(subject,refine)
    goals=sequence(AXES[axis],sign)
    policy=Coordinator(axes(state),library["responses"])
    reference=reviewed(route,refine)
    evidence=[]
    for i,goal in enumerate(goals):
        baseline=deepcopy(policy)
        actual,command=policy.execute(space,state,goal)
        if reference[i]!=command:
            raise ValueError("original motion changed before intervention")
        if i+1<len(goals):
            future=goals[i+1]
            original=policy.choose(axes(actual),future)
            assert original==reference[i+1]["command"]
            for p in probes:
                pulse,offset=divmod(p["tick"],space.period)
                if pulse!=i:
                    continue
                altered=deepcopy(baseline)
                intervention=Slip(space.assembly,p["group"],offset)
                other,observed=altered.execute(space,state,goal,tick=intervention.tick)
                assert intervention.remaining<0 and observed["command"]==command["command"]
                choice=altered.choose(axes(other),future)
                replay={}
                if choice!=original:
                    for label,index in (("keep",original),("switch",choice)):
                        _,result=space.play(other,index)
                        move=np.array(result["delta"])
                        replay[label]=dict(cost=cost(move,result["drift"],future),delta=move.tolist(),
                                           progress=float(move[::2]@future),minUp=result["minUp"])
                evidence.append(dict(group=p["group"],tick=p["tick"],original=original,
                    changed=choice,replay=replay,
                    estimateOnly=altered.choose(axes(actual),future),
                    poseOnly=policy.choose(axes(other),future),
                    difference=float(np.linalg.norm(np.subtract(command["delta"],observed["delta"])))))
        state=actual
    return evidence


def run(task):
    tag,route,probes=task
    levels=[observe(route,probes,refine) for refine in (1,2)]
    (FEEDBACK/(tag+".json")).write_text(json.dumps(levels,allow_nan=False),encoding="utf8")
    return tag,len(levels[0])


def inputs():
    report=load("contact-report",ROOT)
    for tag,_,route in tasks():
        if route:
            samples=[t for t in report[tag]["samples"] if t["resolved"]]
            if samples:
                yield tag,route,samples


if __name__=="__main__":
    FEEDBACK.mkdir(exist_ok=True)
    parallel(run,list(inputs()))
