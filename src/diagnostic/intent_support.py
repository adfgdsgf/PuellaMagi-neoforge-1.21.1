"""Observe normal loads throughout an exact replay, including free motion between actions."""
from collections import Counter
import json
from intent_paths import source
from intent_review import REVIEW
from intent_trial import ROOT, key, load, parallel, subjects

SUPPORT=ROOT/"intent-support"


class LoadTrace:
    def __init__(self,assembly):
        self.assembly=assembly
        self.samples=self.unloaded=self.gap=self.longest=0

    def __call__(self,state):
        force,_=self.assembly.signals(state)
        self.samples+=1
        if force:
            self.gap=0
        else:
            self.unloaded+=1
            self.gap+=1
            self.longest=max(self.longest,self.gap)

    def result(self):
        return dict(samples=self.samples,unloaded=self.unloaded,
                    longestTicks=self.longest/self.assembly.substeps)


def confirmed(report):
    return {(r["axis"],r["sign"]) for r in report["tests"] if r.get("confirmed")}


def inspect(task):
    subject,routes=task
    tag=key(subject)
    measurements=[]
    rows=load(tag,REVIEW)
    for refine in (1,2):
        _,space,initial,_=source(subject,refine)
        for axis,sign in sorted(routes):
            trial,=[r for r in rows if (r["axis"],r["sign"],r["refine"])==(axis,sign,refine)]
            state=initial
            trace=LoadTrace(space.assembly)
            for step in trial["records"]:
                state,actual=space.play(state,step["command"],trace)
                if any(step[k]!=v for k,v in actual.items()):
                    raise ValueError("measurement changed the trajectory")
            assert trace.samples==len(trial["records"])*space.period*space.assembly.substeps
            measurements.append(dict(axis=axis,sign=sign,refine=refine,**trace.result()))
    (SUPPORT/(tag+".json")).write_text(json.dumps(measurements,allow_nan=False),encoding="utf8")
    return tag,len(measurements)


if __name__=="__main__":
    SUPPORT.mkdir(exist_ok=True)
    report=load("intent-report",ROOT)
    tasks=[(s,routes) for s in subjects() if (routes:=confirmed(report[key(s)]))]
    parallel(inspect,tasks)
    steady=Counter()
    for subject,routes in tasks:
        trials=load(key(subject),SUPPORT)
        for axis,sign in routes:
            matches=[r for r in trials if (r["axis"],r["sign"])==(axis,sign)]
            assert sorted(r["refine"] for r in matches)==[1,2]
            if all(r["unloaded"]==0 for r in matches):
                steady[axis]+=1
    print("continuously loaded",dict(steady))
