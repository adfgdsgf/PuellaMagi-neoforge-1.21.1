"""Direction switches. Same candidates for all targets. No changes to root pose or velocity."""
import json
import numpy as np
from coordination import follow
from infer import PIXEL
from pose_intervention import orientation
from intent_trial import DEST, ROOT, subjects, key, prepare, parallel, load, fingerprint

RESULT=ROOT/"intent-paths"
# World-space requests belong to the fixture, not the policy.
AXES={"z":(0,1),"x":(1,0)}
COUNT=3


def sequence(direction,sign):
    vec=tuple(v*sign for v in direction)
    return [vec]*COUNT+[tuple(-u for u in vec)]*COUNT


def evaluate(rows,directions,rest):
    steps=[]
    for r,goal,b in zip(rows,directions,rest,strict=True):
        movement=np.array(r["delta"])[[0,2]]
        lateral=np.array([-goal[1],goal[0]])
        axial=float(movement@goal)
        side=float(movement@lateral)
        relative=float((movement-np.array(b["delta"])[[0,2]])@goal)
        steps.append(dict(axial=axial,side=side,relative=relative,
                          within=bool(orientation(r["up"])=="z-" and r["minUp"]>0 and r["grounded"] and
                                      min(axial,relative)>max(abs(side),r["drift"],0))))
    phases=[]
    for j in range(0,len(steps),COUNT):
        section=steps[j:j+COUNT]
        distance=sum(s["axial"] for s in section)
        relative=sum(s["relative"] for s in section)
        phases.append(dict(distance=distance,relative=relative,
                           sustained=all(s["within"] for s in section) and min(distance,relative)>PIXEL))
    return dict(steps=steps,phases=phases,success=all(p["sustained"] for p in phases))


def schedule(space,state,trained,keys=AXES,**kwargs):
    rest=follow(space,state,trained,[(0,0)]*(COUNT*2))
    runs={}
    for axis in keys:
        trials=[]
        for sign in (1,-1):
            goals=sequence(AXES[axis],sign)
            records=follow(space,state,trained,goals,**kwargs)
            trials.append(dict(sign=sign,records=records,**evaluate(records,goals,rest)))
        runs[axis]=trials
    return dict(runs=runs,rest=rest)


def source(subject,refine=1):
    train=load(key(subject),DEST)
    space,state,start=prepare(subject,refine)
    if fingerprint(space)!=train["fingerprint"]:
        raise ValueError("calibration and replay use different motion inputs")
    return train,space,state,start


def measure(subject):
    tag=key(subject)
    train=load(tag,DEST)
    result=dict(status=train["status"])
    if result["status"]=="ready":
        try:
            train,space,state,start=source(subject)
            result.update(schedule(space,state,train["responses"]))
        except (ValueError,RuntimeError) as e:
            result.update(status="unresolved",error=str(e))
    (RESULT/(tag+".json")).write_text(json.dumps(result,allow_nan=False),encoding="utf8")
    return tag,result["status"]


if __name__=="__main__":
    RESULT.mkdir(exist_ok=True)
    parallel(measure,list(subjects()))
