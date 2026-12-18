"""Which contacts carry a measured directional split? Change grip only after the fork."""
import json
import numpy as np
from contact_trace import ContactTrace
from goal_trial import Experiment, Request, SEED, OUT, ROOT, load, ordered, parallel
from goal_review import reconstruct, reorder
from goal_report import summary
from motion_timing import Motion

GRIP=ROOT/"goal-traction"


def compare(task,level,refinement):
    ex=Experiment(task,refinement)
    a=ex.a
    ex.search.repertoire=reorder(ex)
    prefix,tails=reconstruct(ex.search.repertoire,level)
    d=a.restore(ex.initial)
    for control in prefix:
        a.tick(d,control)
    fork=a.snapshot(d)
    origin=Motion.read(a,d).center
    axis=np.array(level["axis"])

    def run(program):
        state=a.restore(fork)
        observer=ContactTrace(a,ex.recording)
        for target in program:
            observer.tick(state,target)
        end=Motion.read(a,state)
        if np.any(state.warning.number) or not np.isfinite(end.center).all():
            raise ValueError("unstable traction branch")
        return float((end.center-origin)[::2]@axis),observer

    result={}
    for name in ("continue","reverse"):
        program=tails[name]
        travel,normal=run(program)
        if normal.frames!=[f for p in level["branches"][name] for f in p["contacts"]]:
            raise ValueError("unexpected branch contact")
        sources=sorted({k for r in normal.frames for k in r["patches"]})
        effects={}
        for key in sources:
            with a.frictionless(normal.groups[key]):
                distance,control=run(program)
                old=level["branches"][name]
                request=Request(np.array(old[0]["request"]))
                replanned=ex.respond(fork,request,SEED)
                if old[0]["forecast"]!=replanned[0]["forecast"]:
                    raise ValueError("different initial candidates")
                end=np.array(replanned[-1]["samples"][-1]["center"])
                changed=any(r["hash"]!=s["hash"] for r,s in zip(replanned,old,strict=True))
            supported=[r["patches"][key] for r in control.frames if key in r["patches"]]
            if any(any(p["push"]) for p in supported):
                raise ValueError("friction control failed")
            effects[key]=dict(travel=distance,retained=bool(supported),
                              reselected=changed,adapted=float((end-origin)[::2]@axis),
                              choices=[s["index"] for s in replanned])
        result[name]=dict(actual=travel,without=effects)
    return result


def measure(task):
    tag=task[0]
    data=load(tag,OUT)
    pair=[compare(task,row,refine) for refine,row in enumerate(data["levels"],1)]
    (GRIP/(tag+".json")).write_text(json.dumps(pair,allow_nan=False),encoding="utf8")
    return tag,len(pair)


if __name__=="__main__":
    GRIP.mkdir(exist_ok=True)
    parallel(measure,[t for t in ordered() if summary(load(t[0],OUT))["flags"]["steer"]])
