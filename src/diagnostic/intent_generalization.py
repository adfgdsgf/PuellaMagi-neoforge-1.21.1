"""Unseen sequences: turn twice, preserve momentum and reuse the exact original library."""
from math import sqrt
import json
from coordination import follow
from intent_paths import source, evaluate, COUNT, RESULT
from intent_review import passed
from intent_trial import ROOT, key, subjects, parallel, load

TURNS=ROOT/"intent-turns"


def requests(side):
    # A bent path and its mirror. Neither has been used to construct or select the command library.
    waypoints=[(0.,1.),(side/sqrt(2),1/sqrt(2)),(side,0.)]
    return [point for point in waypoints for _ in range(COUNT)]


def test_turns(subject):
    tag=key(subject)
    results=[]
    for refine in (1,2):
        train,space,state,_=source(subject,refine)
        library=train["responses"]
        idle=follow(space,state,library,[(0.,0.)]*(3*COUNT))
        for side in (-1,1):
            goals=requests(side)
            records=follow(space,state,library,goals)
            locked=follow(space,state,library,[goals[0]]*len(goals))
            assert locked[:COUNT]==records[:COUNT]
            score=evaluate(records,goals,idle)
            control=evaluate(locked,goals,idle)
            results.append(dict(refine=refine,side=side,records=records,score=score,held=control))
    (TURNS/(tag+".json")).write_text(json.dumps(results,allow_nan=False),encoding="utf8")
    return tag,sum(t["score"]["success"] for t in results)


if __name__=="__main__":
    TURNS.mkdir(exist_ok=True)
    parallel(test_turns,[s for s in subjects() if any(passed(load(key(s),RESULT)))])
