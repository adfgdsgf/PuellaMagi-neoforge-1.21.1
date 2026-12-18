"""Matched-budget trials. Only a common phase or per-group phase proposal can vary."""
import json
import numpy as np
from contact_trace import ContactTrace
from contact_feedback import Slip
from contact_trial import MOTION, Recording, load, reviewed, ROOT
from intent_trial import instrument, parallel
from intent_paths import source, sequence, AXES
from motion_measure import MaterialPoints
from motion_space import RecordedPath
from group_timing import GroupClock, GroupTiming
from pose_dynamics import REFERENCE_FRICTION
from timing_trial import Playback, outcome
import timing_walk
import timing_surface

OUT=ROOT/"group-trials"
FULL=ROOT/"group-walk"


def inputs():
    for tag,item in timing_walk.inputs():
        yield tag,item,None
    for tag,route in timing_surface.inputs():
        yield tag,route[0][0],route


def assemble(task,refine,continuous=False):
    tag,(_,label,run,_,body),route=task
    recording=Recording(load(label,MOTION/f"run-{run}"))
    if route is None:
        a=instrument(recording,(),body["gravity"],refine)
        state,_=a.settle(0,REFERENCE_FRICTION)
        path=RecordedPath(a,recording)
        command=0
    else:
        _,path,state,_=source(route[0],refine)
        command=reviewed(route,refine)[0]["command"]
    clock=GroupClock(path,command)
    if continuous:
        if not isinstance(path,RecordedPath):
            raise ValueError("continued timing requires a recording through the end")
        clock.active=path.period
    return recording,state,clock


def slip_tick(clock):
    # Use identical world time even if observation continues into the second half.
    return clock.space.duration//2-1


def disturbance(clock):
    sources=clock.space.assembly.sources
    return Slip(clock.space.assembly,"+".join(dict.fromkeys(sources.values())),slip_tick(clock))


class MotionTrial:
    """Hold the common initial state and the undisturbed reference fixed across policies."""
    def __init__(self,task,refine,continuous=False):
        self.recording,self.state,self.clock=assemble(task,refine,continuous)
        path=self.clock.space
        a=path.assembly
        self.sensor=MaterialPoints(a)
        regular=Playback(self.clock,a.tick,sensor=self.sensor)
        _,original=path.play(self.state,self.clock.index,tick=regular.tick)
        self.reference=regular.samples
        route=task[2]
        self.goal=sequence(AXES[route[1]],route[2])[0] if route else np.array(original["delta"])[::2]
        self.info=dict(groups=path.groups,startUp=self.state.xmat[1].reshape(3,3)[1].tolist(),
                       referenceUp=original["minUp"],steps=a.substeps,active=self.clock.active,
                       slip=slip_tick(self.clock))

    def run(self,planner=None):
        clock=self.clock
        path=clock.space
        physics=ContactTrace(path.assembly,self.recording,disturbance(clock).tick)
        playback=Playback(clock,physics.tick,planner,sensor=self.sensor)
        _,record=path.play(self.state,clock.index,tick=playback.tick)
        metrics=outcome(playback,self.reference,record,self.goal)
        metrics.update(phases=[clock.phases(x) for x in playback.decisions],
                       forecasts=planner.predictions if planner else 0,
                       contacts=physics.frames,seconds=playback.seconds,
                       material=[float(np.linalg.norm(s.measured-r.measured))
                                 for s,r in zip(playback.samples,self.reference,strict=True)],
                       up=[s.vertical.tolist() for s in playback.samples])
        return metrics,physics


def trial(task,refine,continuous=False):
    session=MotionTrial(task,refine,continuous)
    result=dict(session.info)
    for mode in ("fixed","shared","independent"):
        planner=None if mode=="fixed" else GroupTiming(session.clock,session.reference,session.sensor,
                                                      mode=="independent")
        result[mode],_=session.run(planner)
    return result


def measure(task,continuous=False):
    tag,item,route=task
    levels=[trial(task,n,continuous) for n in (1,2)]
    folder=FULL if continuous else OUT
    data=dict(kind=item[0],mode="route" if route else "walk",levels=levels)
    (folder/(tag+".json")).write_text(json.dumps(data,allow_nan=False),encoding="utf8")
    return tag,[r["independent"]["forecasts"] for r in levels]


if __name__=="__main__":
    import sys
    from functools import partial
    continuous="--continuous" in sys.argv
    (FULL if continuous else OUT).mkdir(exist_ok=True)
    parallel(partial(measure,continuous=continuous),[t for t in inputs() if not continuous or t[2] is None])
