"""After the blind experiment, remove a newly observed contact from forecast continuations only."""
from contextlib import nullcontext
import json
import numpy as np
from contact_trace import Interval
from group_trial import MotionTrial, disturbance
from motion_timing import Forecast
from motion_horizon import HorizonTiming
from horizon_trial import WINDOW, inputs, OUT
from horizon_replay import sacrifices, rms
from intent_trial import ROOT, load


class Inspection(Forecast):
    """Replay identical proposals. The first tick and the whole decision prefix stay untouched."""
    def __init__(self,planner,state,case,cutoff):
        super().__init__(planner,case["decision"],state)
        self.cutoff=cutoff
        self.keys=case["group"].split("+")
        self.keys_by_geom={key:key for key in self.assembly.sources.values()}
        self.paths={}

    def __call__(self,phase):
        self.current=dict(errors=[],loads=[])
        self.paths[phase]=self.current
        return super().__call__(phase)

    def continuation(self,phase,steps):
        self.current=self.paths[phase]
        yield from super().continuation(phase,steps)

    def advance(self,state,i,phase):
        # Once removed, keep the contact disabled through the end of each forecast.
        a=self.assembly
        mask=a.without_contact(self.keys) if self.cutoff is not None and i>=self.cutoff else nullcontext()
        with mask:
            sample=Interval(a,self.keys_by_geom)
            error=super().advance(state,i,phase,sample)
            forces=sample.result()["patches"]
            self.current["errors"].append(float(np.linalg.norm(error)))
            self.current["loads"].append(sum(forces[k]["load"] for k in self.keys if k in forces))
            return error


def probe(session,row,case,cutoff=None):
    clock=session.clock
    a=clock.space.assembly
    d=a.fork(session.state)
    advance=disturbance(clock)
    for i,phase in enumerate(row["rolling"]["phases"][:case["decision"]]):
        advance.tick(d,clock.at(i,phase),None)
    decision=sacrifices(row)[case["decision"]]
    planner=HorizonTiming(clock,session.reference,session.sensor,WINDOW)
    forecast=Inspection(planner,d,case,cutoff)
    try:
        proposed=planner.select(forecast(0.),forecast)
    finally:
        a.model.qpos_spring[:]=forecast.initial[1]
    paths={clock.phases(k):v for k,v in forecast.paths.items()}
    immediate=paths[tuple(decision["immediate"])]
    chosen=paths[tuple(decision["chosen"])]
    if cutoff is None:
        assert np.allclose(decision["chosenErrors"],chosen["errors"],atol=1e-12,rtol=0)
        assert np.allclose(decision["immediateErrors"],immediate["errors"],atol=1e-12,rtol=0)
        assert list(clock.phases(proposed))==decision["chosen"]
    else:
        for branch in paths.values():
            assert not any(branch["loads"][cutoff-case["decision"]:])
    return dict(cutoff=cutoff,winner=clock.phases(proposed),immediate=immediate,chosen=chosen,
                advantage=rms(immediate["errors"])-rms(chosen["errors"]))


def verify():
    tasks={task[0]:task for task in inputs()}
    summary=load("horizon-report",ROOT)
    result=[]
    for group in summary["groups"].values():
        for case in group["counterfactuals"]["contacts"]:
            task=tasks[case["tag"]]
            levels=[]
            for n,row in enumerate(load(task[0],OUT)["levels"],1):
                trial=MotionTrial(task,n,continuous=task[2] is None)
                original=probe(trial,row,case)
                stop=case["decision"]+len(original["chosen"]["errors"])
                cuts=[probe(trial,row,case,i) for i in range(case["tick"],stop)]
                for cut in cuts:
                    prefix=cut["cutoff"]-case["decision"]
                    for label in ("immediate","chosen"):
                        assert cut[label]["errors"][:prefix]==original[label]["errors"][:prefix]
                levels.append(dict(original=original,cuts=cuts))
            result.append(dict(event=case,levels=levels))
    (ROOT/"horizon-contacts.json").write_text(json.dumps(result,allow_nan=False,indent=2),encoding="utf8")
    print("audited",len(result),"paired onset forecasts")


if __name__=="__main__":
    verify()
