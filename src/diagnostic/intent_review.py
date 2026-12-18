"""Paired controls for direction switches. Freeze the training library before testing."""
from pose_dynamics import REFERENCE_FRICTION
import json
import numpy as np
from infer import PIXEL
from intent_paths import RESULT, COUNT, AXES, sequence, evaluate, source
from intent_trial import ROOT, subjects, key, parallel, load
from coordination import follow

REVIEW=ROOT/"intent-review"


def passed(result):
    for name,trials in result.get("runs",{}).items():
        for t in trials:
            if t["success"]:
                yield name,t


def check(subject):
    tag=key(subject)
    trials=load(tag,RESULT)
    tests=list(passed(trials))
    results=[]
    for refinement in (1,2):
        train,space,state,start=source(subject,refinement)
        library=train["responses"]
        zero=[(0,0)]*(2*COUNT)
        def run(goals,**kwargs):
            return follow(space,state,library,goals,**kwargs)
        def drift_control(records):
            # Use the exact dry command sequence on a frictionless plane, not a newly trained policy.
            space.assembly.surface(0)
            passive=run(zero)
            replay=run(zero,forced=[r["command"] for r in records])
            shift=np.cumsum([np.subtract(r["delta"],p["delta"])[[0,2]]
                             for r,p in zip(replay,passive,strict=True)],axis=0)
            return float(max(np.linalg.norm(shift,axis=1)))

        for axis,trial in tests:
            sign=trial["sign"]
            goals=sequence(AXES[axis],sign)
            space.assembly.surface(REFERENCE_FRICTION)
            rest=run(zero)
            records=run(goals)
            scored=evaluate(records,goals,rest)
            # Same earlier inputs, same momentum. Only the second requested direction differs.
            held=run([goals[0]]*len(goals))
            if held[:COUNT]!=records[:COUNT]:
                raise RuntimeError("prefix changed before the goal switched")
            same_goal=evaluate(held,goals,rest)
            no_offset=evaluate(run(goals,together=True),goals,rest)
            no_update=evaluate(run(goals,update=False),goals,rest)
            advantage=scored["phases"][1]["distance"]-same_goal["phases"][1]["distance"]
            drift=drift_control(records)
            sensitivity=[]
            for friction in (.3,.9):
                space.assembly.surface(friction)
                surface=evaluate(run(goals),goals,run(zero))
                sensitivity.append(dict(friction=friction,**surface))
            ok=(scored["success"] and advantage>PIXEL and drift<PIXEL
                and not same_goal["phases"][1]["sustained"])
            results.append(dict(axis=axis,sign=sign,refine=refinement,records=records,score=scored,
                                held=same_goal,originalPhase=no_offset,noUpdate=no_update,
                                advantage=advantage,freeDrift=drift,friction=sensitivity,confirmed=ok))
    (REVIEW/(tag+".json")).write_text(json.dumps(results,allow_nan=False),encoding="utf8")
    return tag,len(tests),sum(r["confirmed"] for r in results)


if __name__=="__main__":
    REVIEW.mkdir(exist_ok=True)
    tasks=[s for s in subjects() if any(passed(load(key(s),RESULT)))]
    parallel(check,tasks)
