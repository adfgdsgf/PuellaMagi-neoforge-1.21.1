"""Compare one-step selection with rolling and computation-limited lookahead."""
import json
from group_trial import OUT as SHORT, FULL, MotionTrial, inputs
from intent_trial import ROOT, load, parallel
from motion_horizon import HorizonTiming

OUT=ROOT/"horizon"
WINDOW=4
MODES=("one","rolling","committed")


def execute(task,refinement,horizon=WINDOW):
    tag,_,route=task
    session=MotionTrial(task,refinement,continuous=route is None)
    result=dict(session.info)
    for mode in MODES:
        planner=HorizonTiming(session.clock,session.reference,session.sensor,
                              1 if mode=="one" else horizon,commit=mode=="committed")
        run,_=session.run(planner)
        run["decisions"]=planner.decisions
        result[mode]=run
    # Detect any change in the prior controller or initial state before comparing horizons.
    old=load(tag,FULL if route is None else SHORT)["levels"][refinement-1]["independent"]
    for field in ("material","contacts","delta","forecasts"):
        if result["one"][field]!=old[field]:
            raise ValueError(f"one-step replay diverged: {tag} {field}")
    return result


def measure(task):
    tag,item,route=task
    result=dict(kind=item[0],mode="route" if route else "walk",horizon=WINDOW,
                levels=[execute(task,n) for n in (1,2)])
    (OUT/(tag+".json")).write_text(json.dumps(result,allow_nan=False),encoding="utf8")
    return tag,[[r[m]["forecasts"] for m in MODES] for r in result["levels"]]


def ordered():
    def burden(task):
        tag,_,route=task
        row=load(tag,SHORT if route else FULL)["levels"][0]
        return sum(row["independent"]["seconds"])
    return sorted(inputs(),key=burden,reverse=True)


if __name__=="__main__":
    OUT.mkdir(exist_ok=True)
    parallel(measure,ordered())
