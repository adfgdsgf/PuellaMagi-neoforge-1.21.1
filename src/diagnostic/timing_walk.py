"""Check the same feedback on unmodified intact animation, including subsequent uncontrolled motion."""
import json
import numpy as np
from contact_trial import tasks, MOTION, ROOT, Recording, load
from intent_trial import instrument, parallel
from motion_space import RecordedPath
from motion_timing import Clock
from motion_measure import MaterialPoints
from pose_dynamics import REFERENCE_FRICTION
from timing_trial import Playback, examine

WALK=ROOT/"timing-walk"


def measure(task):
    tag,(_,label,run,_,body)=task
    recording=Recording(load(label,MOTION/f"run-{run}"))
    levels=[]
    for refinement in (1,2):
        a=instrument(recording,(),body["gravity"],refinement)
        state,_=a.settle(0,REFERENCE_FRICTION)
        path=RecordedPath(a,recording)
        clock=Clock(path,0)
        sensor=MaterialPoints(a)
        reference=Playback(clock,a.tick,sensor=sensor)
        _,record=path.play(state,0,tick=reference.tick)
        # Verify that nominal interpolation is transparent, even during the uncontrolled tail.
        _,raw=path.play(state,0)
        assert raw==record
        probe=dict(group="+".join(dict.fromkeys(a.sources.values())),tick=clock.active//2-1)
        # No intended heading for these samples. Measure planar distance from nominal end.
        goal=np.array(record["delta"])[::2]
        result=examine(path,state,0,goal,clock,reference.samples,probe,sensor)
        result.update(referenceUp=record["minUp"],startUp=state.xmat[1].reshape(3,3)[1].tolist())
        levels.append([result])
    (WALK/(tag+".json")).write_text(json.dumps(levels,allow_nan=False),encoding="utf8")
    return tag,[(x["fixed"]["minUp"],x["live"]["minUp"]) for [x] in levels]


def inputs():
    return [(tag,item) for tag,item,route in tasks() if route is None]


if __name__=="__main__":
    WALK.mkdir(exist_ok=True)
    parallel(measure,inputs())
