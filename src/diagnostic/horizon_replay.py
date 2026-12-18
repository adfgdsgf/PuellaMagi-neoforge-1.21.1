"""Replace only the first choice, then replay the observed later commands from the same state."""
import json
import numpy as np
from infer import EPSILON
from intent_trial import ROOT, load, parallel
from contact_trace import ContactTrace, contact_effect
from motion_timing import Motion
from group_trial import MotionTrial, disturbance
from horizon_trial import ordered, OUT
from timing_trial import Playback

REPLAY=ROOT/"horizon-replay"


def rms(errors):
    return float(np.sqrt(np.mean(np.square(errors))))


def sacrifices(level):
    return {d["tick"]:d for d in level["rolling"]["decisions"]
            if d["chosenErrors"][0]-d["immediateErrors"][0]>EPSILON and
            rms(d["immediateErrors"])-rms(d["chosenErrors"])>EPSILON}


def common(data):
    a,b=data["levels"]
    return sorted(sacrifices(a).keys() & sacrifices(b).keys())


def first_contacts(trace,other,index):
    # A support already touching on the decision tick cannot establish anticipation.
    used=set(trace.frames[index-1]["patches"])
    for step,f in enumerate(other.frames):
        actual=trace.frames[index+step]["patches"]
        used.update(f["patches"])
        if step:
            for key in sorted(actual.keys()-used):
                yield contact_effect(trace,index+step,key)
        used.update(actual)


def replay(task,level,refine,ticks):
    session=MotionTrial(task,refine,continuous=task[2] is None)
    clock=session.clock
    path=clock.space
    a=path.assembly
    data=level["rolling"]
    actual=ContactTrace(a,session.recording,disturbance(clock).tick)
    original=Playback(clock,actual.tick,offsets=data["phases"],sensor=session.sensor)
    path.play(session.state,clock.index,tick=original.tick)
    if actual.frames!=data["contacts"]:
        raise ValueError("frozen choices changed contacts")
    alternatives=sacrifices(level)
    evidence=[]
    for i in ticks:
        if i<=level["slip"]:
            raise ValueError("choice preceded perturbation")
        choice=alternatives[i]
        state=a.restore(actual.checkpoints[i][0])
        other=ContactTrace(a,session.recording)
        errors=[]
        for j in range(i,i+choice["steps"]):
            phases=choice["immediate"] if j==i else data["phases"][j]
            other.tick(state,clock.at(j,phases))
            sample=Motion.read(a,state,session.sensor)
            errors.append(float(np.linalg.norm(sample.measured-session.reference[j].measured)))
        observed=data["material"][i:i+len(errors)]
        if not np.allclose([observed[0],errors[0]],
                           [choice["chosenErrors"][0],choice["immediateErrors"][0]],atol=1e-12,rtol=0):
            raise ValueError("different starting response")
        if np.any(state.warning.number) or not np.all(np.isfinite(errors)):
            raise ValueError("unstable replay")
        contacts=list(first_contacts(actual,other,i))
        for c in contacts:
            c["up"]=data["up"][c["tick"]]
        evidence.append(dict(tick=i,errors=errors,observed=observed,contacts=contacts,
                             advantage=rms(errors)-rms(observed)))
    return evidence


def measure(task):
    tag=task[0]
    data=load(tag,OUT)
    ticks=common(data)
    paired=[replay(task,row,n,ticks) if ticks else [] for n,row in enumerate(data["levels"],1)]
    (REPLAY/(tag+".json")).write_text(json.dumps(paired,allow_nan=False),encoding="utf8")
    return tag,len(ticks)


if __name__=="__main__":
    REPLAY.mkdir(exist_ok=True)
    parallel(measure,ordered())
