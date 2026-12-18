"""Probe contact after playback. Neither contact labels nor results reach the decision maker."""
import json
import numpy as np
from group_trial import assemble, inputs, disturbance, OUT, FULL
from intent_trial import ROOT, parallel, load
from contact_trace import ContactTrace, contact_effect
from timing_trial import Playback

CONTACTS=ROOT/"group-contacts"
EXTENDED=ROOT/"group-contacts-walk"


def onsets(row):
    previous={}
    for i,(shared,independent) in enumerate(zip(row["shared"]["contacts"],
                                                 row["independent"]["contacts"],strict=True)):
        patches=independent["patches"]
        if i>row["slip"]:
            for key in patches:
                if key not in previous and key not in shared["patches"]:
                    yield i,key
        previous=patches


def matched(data):
    a,b=data["levels"]
    return sorted(set(onsets(a)) & set(onsets(b)))


def examine(task,refine,row,tests,continuous):
    recording,state,clock=assemble(task,refine,continuous)
    path=clock.space
    a=path.assembly
    def replay(phases):
        observer=ContactTrace(a,recording,disturbance(clock).tick)
        play=Playback(clock,observer.tick,offsets=phases)
        path.play(state,clock.index,tick=play.tick)
        return observer
    phases=row["independent"]["phases"]
    # Keep the mean time of each frame, removing only differences between active groups.
    aligned=replay([float(np.mean(p)) for p in phases])
    actual=replay(phases)
    if actual.frames!=row["independent"]["contacts"]:
        raise ValueError("frozen phase replay diverged")

    evidence=[]
    for i,key in tests:
        if i-1<=row["slip"]:
            # The dry branch replays an ordinary tick. Its negative control must be ordinary too.
            continue
        probe=contact_effect(actual,i,key)
        probe.update(alignedAbsent=key not in aligned.frames[i]["patches"],
                     fixedAbsent=key not in row["fixed"]["contacts"][i]["patches"],
                     up=row["independent"]["up"][i])
        evidence.append(probe)
    return evidence


def measure(task,continuous=False):
    tag=task[0]
    data=load(tag,FULL if continuous else OUT)
    tests=matched(data)
    levels=[examine(task,i,row,tests,continuous) for i,row in enumerate(data["levels"],1)]
    folder=EXTENDED if continuous else CONTACTS
    (folder/(tag+".json")).write_text(json.dumps(levels,allow_nan=False),encoding="utf8")
    return tag,len(tests)


if __name__=="__main__":
    import sys
    from functools import partial
    continuous="--continuous" in sys.argv
    (EXTENDED if continuous else CONTACTS).mkdir(exist_ok=True)
    tasks=[t for t in inputs() if not continuous or t[2] is None]
    parallel(partial(measure,continuous=continuous),
             [t for t in tasks if matched(load(t[0],FULL if continuous else OUT))])
