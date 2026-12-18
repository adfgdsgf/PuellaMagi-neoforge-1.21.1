"""A common stimulus library for every eligible state, before it sees a target."""
import os
import json
from concurrent.futures import ProcessPoolExecutor,as_completed
from pose_trial import cases, MOTION, ROOT, RAW, Recording, Assembly, load
from pose_intervention import orientation
from pose_review import precision
from pose_dynamics import REFERENCE_FRICTION, TICK
from hashlib import sha256
from motion_space import MotionSpace
import numpy as np
import mujoco as mj

DEST=ROOT/"intent"


def subjects():
    for item in cases():
        _,label,run,_,_=item
        raw=load(f"{label}-{run}",RAW)
        if "error" in raw:
            continue
        sample=next(t for t in raw["trials"] if t["condition"]=="absent")
        for obs in sample["observations"]:
            if obs["friction"] and orientation(obs["settled"]["up"])=="z-":
                yield item,obs["speed"]


def key(subject):
    (_,label,run,_,_),speed=subject
    return f"{label}-{run}-{speed:g}"


def instrument(recording,groups,gravity,refine):
    a=Assembly(recording,groups,gravity)
    a.model.opt.integrator=mj.mjtIntegrator.mjINT_RK4
    a.substeps=precision(a)*refine
    a.model.opt.timestep=TICK/a.substeps
    return a


def prepare(subject,refine=1):
    (_,label,run,groups,body),speed=subject
    recording=Recording(load(label,MOTION/f"run-{run}"))
    a=instrument(recording,groups,body["gravity"],refine)
    initial,start=a.settle(speed,REFERENCE_FRICTION)
    return MotionSpace(a,recording),initial,start


def fingerprint(space):
    return sha256(np.ascontiguousarray(space.commands).tobytes()).hexdigest()


def calibrate(subject):
    tag=key(subject)
    (kind,_,run,_,_),speed=subject
    output=dict(kind=kind,run=run,entry=speed)
    try:
        space,state,start=prepare(subject)
        output.update(start=start,groups=space.groups,families=space.families,
                      steps=space.assembly.substeps,fingerprint=fingerprint(space))
        if orientation(start["up"])!="z-":
            output["status"]="pose_not_repeated"
        elif not space.groups:
            output["status"]="no_active_channels"
        else:
            output["responses"]=[space.play(state,i)[1] for i in range(len(space.commands))]
            output["status"]="ready"
    except (ValueError,RuntimeError) as error:
        output.update(status="unresolved",error=str(error))
    (DEST/(tag+".json")).write_text(json.dumps(output,allow_nan=False),encoding="utf8")
    return tag,output["status"]


def parallel(function,items):
    os.environ["OPENBLAS_NUM_THREADS"]="1"
    with ProcessPoolExecutor(max_workers=6) as pool:
        for task in as_completed([pool.submit(function,item) for item in items]):
            print(*task.result(),flush=True)


if __name__=="__main__":
    DEST.mkdir(exist_ok=True)
    parallel(calibrate,list(subjects()))
