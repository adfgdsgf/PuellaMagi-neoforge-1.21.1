"""Audit sustained drift candidates with independent integrations of the same capture."""
from concurrent.futures import ProcessPoolExecutor
import json
import os
import mujoco as mj
import numpy as np
from infer import PIXEL
from pose_trial import RAW, MOTION, ROOT, Recording, Assembly, load, cases
from pose_dynamics import REFERENCE_FRICTION, TICK


REVIEW=ROOT/"pose-review"


def motion(obs):
    # Pair COM positions only after the passive drop. Skip the first quarter (motion onset).
    displacement=np.subtract(obs["walk"]["trace"],obs["idle"]["trace"])
    changes=np.diff(displacement[len(displacement)//4-1::len(displacement)//4],axis=0)
    net=np.subtract(obs["walk"]["end"],obs["idle"]["end"])
    direction=0
    for sign in (-1,1):
        if np.all(sign*changes[:,2]>PIXEL) and sign*net[2]>PIXEL:
            direction=sign
    return dict(net=net.tolist(),windows=changes[:,2].tolist(),direction=direction)


def precision(assembly):
    model=assembly.model
    d=mj.MjData(model)
    mj.mj_forward(model,d)
    inertia=np.empty((model.nv,model.nv))
    mj.mj_fullM(model,d,inertia)
    # Resolve the largest initial damping rate instead of using a separate step per creature.
    root=np.sqrt(model.dof_damping)
    damping=root[:,None]*np.linalg.solve(inertia,np.diag(root))
    rate=np.linalg.eigvalsh(damping)[-1]
    return max(48,int(np.ceil(TICK*rate/1.6)))


def replay(a,d,friction):
    a.surface(friction)
    states={name:a.play(d,name) for name in ("idle","walk")}
    row=motion(states)
    row.update(grounded=states["walk"]["grounded"],up=states["walk"]["up"],
               loads=states["walk"]["loads"],idleEnd=states["idle"]["end"])
    return row


def rerun(task):
    (kind,label,run,expected,body),speeds=task
    tag=f"{label}-{run}"
    out=dict(kind=kind,run=run,cases=[])
    try:
        rec=Recording(load(label,MOTION/f"run-{run}"))
        a=Assembly(rec,expected,body["gravity"])
        n=precision(a)
        a.model.opt.integrator=mj.mjtIntegrator.mjINT_RK4
        for steps in (n,2*n):
            a.substeps=steps
            a.model.opt.timestep=TICK/steps
            for speed in speeds:
                d,settled=a.settle(speed,REFERENCE_FRICTION)
                dry=replay(a,d,REFERENCE_FRICTION)
                smooth=replay(a,d,0)
                out["cases"].append(dict(speed=speed,steps=steps,settled=settled,dry=dry,smooth=smooth))
    except (RuntimeError,ValueError) as error:
        out["error"]=str(error)
    (REVIEW/(tag+".json")).write_text(json.dumps(out,allow_nan=False),encoding="utf8")
    return tag,out.get("error","ok")


def selected():
    for row in cases():
        _,label,i,_,_=row
        trial=load(f"{label}-{i}",RAW)
        if "error" in trial:
            continue
        candidates=[o["speed"] for o in trial["trials"][-1]["observations"]
                    if o["friction"] and motion(o)["direction"]]
        if candidates:
            yield row,candidates


if __name__=="__main__":
    os.environ["OPENBLAS_NUM_THREADS"]="1"
    REVIEW.mkdir(parents=True,exist_ok=True)
    tasks=list(selected())
    with ProcessPoolExecutor(max_workers=6) as pool:
        for name,status in pool.map(rerun,tasks):
            print(name,status,flush=True)
