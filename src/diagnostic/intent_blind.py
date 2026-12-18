"""Counterfactual: can the route be completed by blindly repeating the opening action?"""
from intent_generalization import TURNS, requests
from intent_review import REVIEW, passed
from intent_paths import RESULT, AXES, sequence, evaluate, source
from intent_trial import key, subjects, load, parallel, ROOT
from coordination import follow
import json

BLIND=ROOT/"intent-blind"


def validated(tag):
    if not any(passed(load(tag,RESULT))):
        return []
    trials=load(tag,REVIEW)
    turns=load(tag,TURNS)
    routes=[]
    for row in trials:
        if not row["confirmed"]:
            continue
        matching=[r for r in trials if r["axis"]==row["axis"] and r["sign"]==row["sign"]]
        if len(matching)==2 and all(r["confirmed"] for r in matching):
            routes.append((row["axis"],row["sign"],row["refine"],row["records"]))
    for row in turns:
        matching=[r for r in turns if r["side"]==row["side"]]
        if len(matching)==2 and all(r["score"]["success"] and not r["held"]["success"] for r in matching):
            routes.append(("turn",row["side"],row["refine"],row["records"]))
    return routes


def blind(subject):
    tag=key(subject)
    tests=validated(tag)
    result=[]
    for refine in (1,2):
        train,space,state,start=source(subject,refine)
        rest={}
        for direction,sign,level,records in tests:
            if level!=refine:
                continue
            goals=requests(sign) if direction=="turn" else sequence(AXES[direction],sign)
            opening=records[0]["command"]
            if len(goals) not in rest:
                rest[len(goals)]=follow(space,state,train["responses"],[(0,0)]*len(goals))
            fixed=follow(space,state,train["responses"],goals,forced=[opening]*len(goals))
            if records[0]!=fixed[0]:
                raise RuntimeError("first pulse changed")
            outcome=evaluate(fixed,goals,rest[len(goals)])
            result.append(dict(axis=direction,sign=sign,refine=refine,command=opening,**outcome))
    (BLIND/(tag+".json")).write_text(json.dumps(result,allow_nan=False),encoding="utf8")
    return tag,len(result),sum(r["success"] for r in result)


if __name__=="__main__":
    BLIND.mkdir(exist_ok=True)
    parallel(blind,[s for s in subjects() if validated(key(s))])
