"""Compare intact recorded commands with the earlier unmodified goal-switching trials."""
import json
import numpy as np
import mujoco as mj
from contact_trace import ContactTrace
from pose_dynamics import REFERENCE_FRICTION, TICK
from contact_events import analyze,probes
from pose_trial import cases, MOTION, Recording, load, ROOT, RAW
from intent_support import confirmed
from intent_trial import instrument, parallel, subjects, key
from intent_paths import source
from intent_review import REVIEW

OUT=ROOT/"ground-contacts"


def tasks():
    # Same independent capture as the earlier single-support checks.
    for item in cases():
        _,label,run,_,_=item
        if run==2 and "error" not in load(f"{label}-{run}",RAW):
            yield f"{label}-{run}",item,None
    report=load("intent-report",ROOT)
    for subject in subjects():
        tag=key(subject)
        for axis,sign in sorted(confirmed(report[tag])):
            yield f"{tag}-{axis}{sign}",subject[0],(subject,axis,sign)


def intact(recording,body,refine):
    a=instrument(recording,(),body["gravity"],refine)
    start,_=a.settle(0,REFERENCE_FRICTION)
    state=a.fork(start)
    trace=ContactTrace(a,recording)
    for target in a.targets[a.steps:]:
        trace.tick(state,target)
    mj.mj_forward(a.model,state)
    if np.any(state.warning.number) or not np.isfinite(state.qpos).all():
        raise ValueError("unstable replay")
    return trace,state.subtree_com[1]-start.subtree_com[1]


def reviewed(route,refine):
    subject,axis,sign=route
    trial,=[r for r in load(key(subject),REVIEW)
            if (r["axis"],r["sign"],r["refine"])==(axis,sign,refine)]
    return trial["records"]


def directed(recording,route,refine):
    _,space,state,_=source(route[0],refine)
    start=state.subtree_com[1].copy()
    trace=ContactTrace(space.assembly,recording)
    for command in reviewed(route,refine):
        state,actual=space.play(state,command["command"],tick=trace.tick)
        if any(command[k]!=v for k,v in actual.items()):
            raise RuntimeError("observation changed the route")
    return trace,state.subtree_com[1]-start


def measure(task):
    tag,(kind,label,run,_,body),route=task
    rec=Recording(load(label,MOTION/f"run-{run}"))
    result=dict(kind=kind,mode="intent" if route else "walk",levels=[])
    for refine in (1,2):
        trace,delta=directed(rec,route,refine) if route else intact(rec,body,refine)
        if refine==1:
            selection=probes(trace.frames)
        level=analyze(trace,selection)
        level.update(delta=delta.tolist(),gravity=(trace.a.model.opt.gravity*TICK**2).tolist())
        result["levels"].append(level)
    (OUT/(tag+".json")).write_text(json.dumps(result,allow_nan=False),encoding="utf8")
    return tag,[(len(r["changes"]),len(r["returns"])) for r in result["levels"]]


if __name__=="__main__":
    OUT.mkdir(exist_ok=True)
    parallel(measure,list(tasks()))
