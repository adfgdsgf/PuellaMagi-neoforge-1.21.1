"""Re-test low postures without the observed contact motion or its tangential friction."""
from pose_dynamics import REFERENCE_FRICTION
from collections import Counter
import json
import numpy as np
import mujoco as mj
from infer import PIXEL, EPSILON
from pose_review import REVIEW, motion, selected, Assembly, Recording, MOTION, ROOT, load, RAW


def orientation(up):
    # Express the vertical axis in model coordinates. Does not control simulated motion.
    axis=max(range(3),key=lambda k:abs(up[k]))
    return ("x","y","z")[axis]+("+" if up[axis]>0 else "-")


def consistent(dry,review,speed):
    runs=[r for r in review["cases"] if r["speed"]==speed]
    direction=motion(dry)["direction"]
    if "error" in review or len(runs)!=2 or not direction:
        return False
    return all(r["dry"]["direction"]==direction and
               np.linalg.norm(np.array(r["smooth"]["net"])[[0,2]])<PIXEL for r in runs)


def rerun(item,speed,steps):
    kind,label,run,expected,body=item
    rec=Recording(load(label,MOTION/f"run-{run}"))
    a=Assembly(rec,expected,body["gravity"],steps)
    a.model.opt.integrator=mj.mjtIntegrator.mjINT_RK4
    initial,start=a.settle(speed,REFERENCE_FRICTION)
    idle=a.play(initial,"idle")
    active=a.play(initial,"walk")
    # Select from recorded contact and input difference, never a semantic limb name.
    keys=[k for k,ch in a.channels.items() if k in active["loads"] and
          np.max(np.abs(a.targets[:a.steps,ch]-a.targets[a.steps:,ch]))>EPSILON]
    disabled=a.play(initial,"walk",neutral=keys)
    sensitivity=[]
    # Keep the original landing pose. Vary both surfaces only during replay.
    for coefficient in (.3,.9):
        a.surface(coefficient)
        other_idle=a.play(initial,"idle")
        other=a.play(initial,"walk")
        sensitivity.append(dict(friction=coefficient,metrics=motion(dict(idle=other_idle,walk=other)),
                                axes=dict(Counter(map(orientation,other["normals"])))))
    a.surface(REFERENCE_FRICTION)
    # All other contacts keep their original material and all motors receive the same motion.
    with a.frictionless(keys):
        free_idle=a.play(initial,"idle")
        free=a.play(initial,"walk")
    return dict(speed=speed,steps=steps,keys=keys,posture=orientation(start["up"]),
                axes=dict(Counter(map(orientation,active["normals"]))),
                active=motion(dict(idle=idle,walk=active)),
                neutral=motion(dict(idle=idle,walk=disabled)),
                frictionless=motion(dict(idle=free_idle,walk=free)),
                sensitivity=sensitivity,contactTicks=active["contacts"])


if __name__=="__main__":
    results=[]
    for item,speeds in selected():
        kind,label,run,_,_=item
        tag=f"{label}-{run}"
        trial=load(tag,RAW)
        review=load(tag,REVIEW)
        for speed in speeds:
            dry=next(o for o in trial["trials"][-1]["observations"] if o["friction"] and o["speed"]==speed)
            if not consistent(dry,review,speed):
                continue
            rows=[r for r in review["cases"] if r["speed"]==speed]
            if any(orientation(r["settled"]["up"])!="z-" or
                   orientation(r["dry"]["up"])!="z-" for r in rows):
                continue
            for r in rows:
                case=rerun(item,speed,r["steps"])
                results.append(dict(kind=kind,run=run,**case))
                print(tag,speed,r["steps"],case["axes"],case["keys"],
                      *(round(case[k]["net"][2],4) for k in ("active","neutral","frictionless")),flush=True)
    (ROOT/"contact-interventions.json").write_text(json.dumps(results,indent=2),encoding="utf8")
