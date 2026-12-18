"""Longer uninterrupted rollouts. No return to a neutral pose at request changes."""
import json
import numpy as np
from goal_trial import ROOT, OUT, WINDOW, SEED, BRANCHES, Experiment, Request, load, parallel, ordered
from goal_report import phase, summary
from goal_review import reorder

LONG=ROOT/"goal-duration"
BLOCKS=6


def selected(task):
    data=summary(load(task[0],OUT))
    return data["flags"]["steer"] or (data["condition"]=="absent" and data["flags"]["forward"])


def run(task,refinement):
    ex=Experiment(task,refinement)
    ex.search.repertoire=reorder(ex)
    state=ex.initial
    begin=ex.settled["center"]
    up=ex.settled["up"]
    axis=np.array([0.,1.])
    record={}
    for i,(name,scale) in enumerate(zip(BRANCHES,(1.,-1.,0.),strict=True)):
        request=Request(axis*ex.speed*scale)
        steps=[]
        for j in range(BLOCKS):
            choice=ex.search.evaluate(ex.a.restore(state),[SEED,i*BLOCKS+j])
            state,r=ex.execute(state,choice,request)
            steps.append(r)
        stats=phase(steps,begin,axis,up)
        begin=steps[-1]["samples"][-1]["center"]
        stats["startSpeed"]=float(np.linalg.norm(np.array(steps[0]["samples"][0]["step"])[::2]))
        stats["end"]=begin
        stats["lateTravel"]=float(sum(stats["windows"][BLOCKS//2:]))
        record[name]=stats
    return record


def measure(task):
    levels=[run(task,n) for n in (1,2)]
    (LONG/(task[0]+".json")).write_text(json.dumps(levels,allow_nan=False),encoding="utf8")
    return task[0],[[round(r[b]["travel"],4) for b in BRANCHES] for r in levels]


if __name__=="__main__":
    LONG.mkdir(exist_ok=True)
    parallel(measure,[t for t in ordered() if selected(t)])
