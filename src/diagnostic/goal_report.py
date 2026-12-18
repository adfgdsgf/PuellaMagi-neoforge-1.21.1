"""Label motion only after the controller has finished. No gait categories in selection."""
import json
from collections import Counter
import numpy as np
from infer import PIXEL, EPSILON
from pose_intervention import orientation
from goal_trial import BRANCHES, WINDOW, SEGMENTS, OUT, ROOT, tasks, load


def phase(steps,start,axis,up):
    samples=[s for step in steps for s in step["samples"]]
    frames=[f for step in steps for f in step["contacts"]]
    axis=np.array(axis)
    centers=np.array([s["center"] for s in samples])
    motions=centers[:,::2]-np.array(start)[::2]
    z=motions@axis
    lateral=motions@[-axis[1],axis[0]]
    speeds=np.array([s["step"] for s in samples])[:,::2]
    windows=np.diff(np.r_[0.,z[WINDOW-1::WINDOW]])
    return dict(travel=float(z[-1]),lateral=float(np.max(np.abs(lateral))),
                excursions=float(np.max(np.linalg.norm(motions,axis=1))),
                finalSpeed=float(np.linalg.norm(speeds[-1])),
                minUp=float(np.min(np.array([s["up"] for s in samples])@np.array(up))),
                windows=windows.tolist(),unloaded=sum(f["unloaded"] for f in frames),
                grounded=any(f["patches"] for f in frames),
                contacts=sorted({k for f in frames for k in f["patches"]}))


def directed(result,sign):
    return (result["minUp"]>0 and result["grounded"] and
            sign*result["travel"]>max(PIXEL,result["lateral"]) and
            all(sign*d>0 for d in result["windows"]))


def describe(level):
    settled=level["settled"]
    axis=level["axis"]
    first=phase(level["prefix"],settled["center"],axis,settled["up"])
    fork=level["prefix"][-1]["samples"][-1]
    outcomes={name:phase(steps,fork["center"],axis,settled["up"])
              for name,steps in level["branches"].items()}
    passive=phase(level["passive"],fork["center"],axis,settled["up"])
    keep,reverse,stop=(outcomes[k] for k in BRANCHES)
    picked=[level["branches"][k][0]["hash"] for k in BRANCHES]
    start=directed(first,1)
    split=keep["travel"]-reverse["travel"]>PIXEL
    bidirectional=split and directed(keep,1) and directed(reverse,-1)
    # Passive braking or never leaving rest is not evidence of deliberate stopping.
    braking=(start and stop["minUp"]>0 and
             stop["excursions"]+PIXEL<min(keep["excursions"],passive["excursions"]) and
             stop["finalSpeed"]+EPSILON<min(keep["finalSpeed"],passive["finalSpeed"]))
    flags=dict(changed=len(set(picked))>1,distinct=len(set(picked))==len(picked),
               split=split,forward=start,both=bidirectional,
               reverse=start and directed(reverse,-1) and split and
                       passive["travel"]-reverse["travel"]>PIXEL,
               steer=start and bidirectional,
               braking=braking,stop=braking and stop["excursions"]<PIXEL and
                   stop["finalSpeed"]*WINDOW*SEGMENTS<PIXEL)
    return dict(orientation=orientation(settled["up"]),first=first,passive=passive,
                outcomes=outcomes,flags=flags)


def summary(data):
    levels=[describe(t) for t in data["levels"]]
    flags={k:all(t["flags"][k] for t in levels) for k in levels[0]["flags"]}
    return dict(kind=data["kind"],condition=data["condition"],
                groups=len(data["levels"][0]["groups"]),flags=flags,levels=levels)


def totals(rows):
    out=Counter()
    for row in rows:
        out["cases"]+=1
        out["immobileInput"]+=row["groups"]==0
        out.update({k:int(v) for k,v in row["flags"].items()})
    return dict(out)


def report():
    return {t[0]:summary(load(t[0],OUT)) for t in tasks()}


if __name__=="__main__":
    result=report()
    (ROOT/"goal-report.json").write_text(json.dumps(result,allow_nan=False,indent=2),encoding="utf8")
    for kind in ("intact","single","absent"):
        print(kind,totals(r for r in result.values() if r["condition"]==kind))
