"""Record actual joint and floor motion; compare decisions with and without motion continuity."""
import json
import numpy as np
from contact_trace import ContactTrace
from goal_trial import ROOT, SEED, Experiment, Request, ordered, parallel
from goal_duration import BLOCKS, selected
from motion_experience import MotionMemory
from motion_exploration import Exploration
from motion_timing import Motion
from pose_dynamics import quaternion
from experience_trial import CAPACITY
from goal_review import check_program

OUT=ROOT/"motion-review"
VARIANTS=("goal","continuous","recent")


def capture(a,d,geoms):
    sample=a.sample(d)
    return [[*sample.geom_xpos[i],*quaternion(sample.geom_xmat[i].reshape(3,3))] for i in geoms]


def record(task,mode):
    ex=Experiment(task,1)
    a=ex.a
    state=a.restore(ex.initial)
    memory=MotionMemory(ex.search,CAPACITY)
    explore=Exploration(ex.search,memory.sensor)
    geoms=list(a.sources)
    trace=ContactTrace(a,ex.recording)
    frames=[capture(a,state,geoms)]
    requests=[]
    moving=memory.sensor.motion
    original=Motion.read(a,state,moving)
    samples=[original]
    choices=[]
    for i,scale in enumerate((1.,-1.,0.)):
        goal=Request(ex.speed*np.array([0.,scale]))
        for j in range(BLOCKS):
            before=memory.sense(state)
            programs=explore.sample(before.command,[SEED,i*BLOCKS+j])
            old=memory.recall(before,goal) if mode=="recent" else None
            nominees=explore.substitute(programs,memory.adapt(before,old))
            choice=ex.search.forecast(state,nominees,motion=moving if mode!="goal" else None)
            index=choice.select(goal)
            response=choice.options[index]
            check_program(ex.search.repertoire,before.command,response.program)
            observed=[]
            for target in response.program:
                trace.tick(state,target)
                frames.append(capture(a,state,geoms))
                sample=Motion.read(a,state,moving)
                samples.append(sample)
                requests.append(goal.velocity.tolist())
                observed.append(dict(center=sample.center,step=sample.step))
            assert np.array_equal(response.centers,[p["center"] for p in observed])
            choices.append(dict(options=len(nominees),recalled=nominees is not programs,
                                selected=nominees is not programs and index==len(programs)-1,
                                history=len(memory.history)))
            if mode=="recent":
                memory.remember(before,response.program,observed)
    dv=np.diff([s.measured for s in samples],axis=0)
    error=np.array([s.step[::2] for s in samples[1:]])-np.array(requests)
    change=np.sqrt(np.sum(dv**2,axis=1))
    return dict(half=a.model.geom_size[geoms].tolist(),parts=[trace.source[a.sources[k]] for k in geoms],
                frames=np.round(frames,6).tolist(),contacts=trace.frames,choices=choices,
                center=[s.center.tolist() for s in samples],up=[s.vertical.tolist() for s in samples],
                shift=float(np.sqrt(np.mean(change**2))),peak=float(max(change)),
                speedError=float(np.sqrt(np.mean(np.sum(error**2,axis=1)))),
                minUp=float(min(s.vertical@original.vertical for s in samples)))


def measure(job):
    task,mode=job
    result=record(task,mode)
    (OUT/(task[0]+"-"+mode+".json")).write_text(json.dumps(result,allow_nan=False),encoding="utf8")
    return task[0],mode,result["shift"],result["speedError"]


def examples():
    return [task for task in ordered() if selected(task) or
            (task[2]=="intact" and task[1][0].startswith("minecraft:"))]


if __name__=="__main__":
    OUT.mkdir(exist_ok=True)
    parallel(measure,[(t,m) for t in examples() for m in VARIANTS])
