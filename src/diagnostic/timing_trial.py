"""Reference, disturbed open loop and same disturbance with within-action observation."""
import json
from time import perf_counter
import numpy as np
from coordination import cost
from intent_paths import source, sequence, AXES
from intent_trial import ROOT, parallel
from contact_feedback import Slip, inputs
from contact_trial import reviewed
from motion_timing import Clock, Motion, Retiming

TIMING=ROOT/"timing"


class Playback:
    def __init__(self,clock,advance,planner=None,offsets=None,sensor=None):
        self.sensor=sensor
        self.clock=clock
        self.advance=advance
        self.planner=planner
        self.offsets=offsets
        self.decisions=[]
        self.samples=[]
        self.seconds=[]

    def tick(self,d,target,observe):
        i=len(self.decisions)
        if target is not self.clock.at(i) and not np.array_equal(target,self.clock.at(i)):
            raise ValueError("clock and executed path differ")
        now=perf_counter()
        if self.planner is not None:
            amount=self.planner.choose(i,d)
        else:
            amount=0. if self.offsets is None else self.offsets[i]
        self.seconds.append(perf_counter()-now)
        self.decisions.append(amount)
        # The environment takes effect only after the decision for this tick.
        self.advance(d,self.clock.at(i,amount),observe)
        self.samples.append(Motion.read(self.clock.space.assembly,d,self.sensor))


def outcome(play,reference,result,goal):
    delta=np.array(result["delta"])
    diffs=np.array([s.difference(r) for s,r in zip(play.samples,reference,strict=True)])
    align=np.array([s.vertical@r.vertical for s,r in zip(play.samples,reference,strict=True)])
    return dict(errors=np.linalg.norm(diffs,axis=1).tolist(),
                final=float(np.linalg.norm(diffs[-1,:3])),peakTilt=float(np.arccos(np.clip(align.min(),-1,1))),
                progress=float(delta[::2]@goal),side=abs(float(delta[::2]@[-goal[1],goal[0]])),
                cost=cost(delta,result["drift"],goal),minUp=result["minUp"],delta=result["delta"])


def examine(space,initial,command,goal,clock,reference,probe,sensor=None):
    tick=probe["tick"]%space.period
    def run(planner=None,offsets=None,perturb=True):
        advance=Slip(space.assembly,probe["group"],tick).tick if perturb else space.assembly.tick
        play=Playback(clock,advance,planner,offsets)
        _,result=space.play(initial,command,tick=play.tick)
        return play,outcome(play,reference,result,goal)

    _,fixed=run()
    planner=Retiming(clock,reference,sensor)
    play,live=run(planner)
    offsets=play.decisions
    if any(offsets[:tick+1]) or live["errors"][:tick+1]!=fixed["errors"][:tick+1]:
        raise RuntimeError("noncausal response")
    # Replay the chosen sequence on undisturbed ground. Does the same timing help by itself?
    clean=run(offsets=offsets,perturb=False)[1] if any(offsets) else None
    return dict(tick=probe["tick"],group=probe["group"],offset=tick,active=clock.active,
                command=command,fixed=fixed,live=live,clean=clean,decisions=offsets,
                seconds=play.seconds,predictions=planner.predictions)


def baseline(space,state,expected,sensor=None):
    clock=Clock(space,expected["command"])
    regular=Playback(clock,space.assembly.tick,sensor=sensor)
    after,record=space.play(state,expected["command"],tick=regular.tick)
    if any(expected[k]!=v for k,v in record.items()):
        raise ValueError("observer changed the reference trajectory")
    return after,clock,regular.samples


def measure(task,directory=TIMING,instrument=None):
    tag,route,probes=task
    goals=sequence(AXES[route[1]],route[2])
    levels=[]
    for refinement in (1,2):
        _,space,state,_=source(route[0],refinement)
        sensor=instrument(space.assembly) if instrument else None
        trials=[]
        for i,expected in enumerate(reviewed(route,refinement)):
            command=expected["command"]
            after,clock,reference=baseline(space,state,expected,sensor)
            for probe in probes:
                if probe["tick"]//space.period==i:
                    trials.append(examine(space,state,command,goals[i],clock,reference,probe,sensor))
            state=after
        assert len(trials)==len(probes)
        levels.append(trials)
    (directory/(tag+".json")).write_text(json.dumps(levels,allow_nan=False),encoding="utf8")
    return tag,len(probes),sum(any(t["decisions"]) for t in trials)


if __name__=="__main__":
    TIMING.mkdir(exist_ok=True)
    parallel(measure,list(inputs()))
