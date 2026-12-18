"""Aggregate identical-budget comparisons without rewarding any named contact or posture."""
from collections import Counter
import json
import numpy as np
from group_trial import OUT, FULL, inputs
from group_contact import CONTACTS, EXTENDED, matched
from pose_intervention import orientation
from intent_trial import load, ROOT
from infer import EPSILON, PIXEL


def suites():
    tasks=list(inputs())
    walk=[tag for tag,_,route in tasks if route is None]
    routes=[tag for tag,_,route in tasks if route is not None]
    yield "walk",OUT,CONTACTS,walk
    yield "route",OUT,CONTACTS,routes
    yield "continuous",FULL,EXTENDED,walk


def diverged(level):
    phases=level["independent"]["phases"]
    return [i for i,p in enumerate(phases) if p and np.ptp(p)>EPSILON]


def response(level,metric,baseline="shared",test="independent"):
    def value(m):
        data=level[m]
        if metric in ("material","errors"):
            x=data[metric][level["slip"]+1:]
            return float(np.sqrt(np.mean(np.square(x))))
        if metric=="inclination":
            return float(np.arccos(np.clip(data["minUp"],-1,1)))
        return data[metric]
    return value(baseline)-value(test)


def observations(tag,data,folder):
    keys=matched(data)
    if not keys:
        return []
    a,b=load(tag,folder)
    results=[]
    for first,second in zip(a,b,strict=True):
        pair=(first,second)
        assert first["tick"]==second["tick"] and first["group"]==second["group"]
        clean=all(t["check"] for t in pair)
        supports=clean and all(t["delta"][1]>EPSILON for t in pair)
        descending=supports and all(t["incoming"][1]<-EPSILON for t in pair)
        upright=all(orientation(t["up"])=="y+" for t in pair)
        isolated=all(t["alignedAbsent"] and t["fixedAbsent"] for t in pair)
        results.append(dict(tag=tag,group=first["group"],tick=first["tick"],clean=clean,
            supports=supports,descending=descending,upright=upright,isolated=isolated,
            active=first["tick"]<data["levels"][0]["active"]-1,
            verticalEffect=[t["delta"][1] for t in pair]))
    return results


def summarize(folder,controls,tags):
    counts=Counter()
    comparisons={}
    events=[]
    timings={mode:[] for mode in ("shared","independent")}
    for tag in tags:
        data=load(tag,folder)
        levels=data["levels"]
        counts["cases"]+=1
        changes=[diverged(r) for r in levels]
        counts["different"]+=all(changes)
        counts["sameTick"]+=bool(set.intersection(*map(set,changes)))
        counts["opposed"]+=all(any(min(p)<-EPSILON and max(p)>EPSILON
                                    for p in r["independent"]["phases"] if p) for r in levels)
        for r in levels:
            for name,values in timings.items():
                values.extend(r[name]["seconds"][r["slip"]+1:r["active"]-1])
        for metric in ("material","errors","final","peakTilt","inclination","cost"):
            diff=[response(r,metric) for r in levels]
            scores=comparisons.setdefault(metric,Counter())
            if min(diff)>EPSILON:
                scores["better"]+=1
            elif max(diff)<-EPSILON:
                scores["worse"]+=1
            else:
                scores["unclear"]+=1
            if metric=="final":
                scores["betterPixel"]+=min(diff)>PIXEL
                scores["worsePixel"]+=max(diff)<-PIXEL
        if all(orientation(r["startUp"])=="y+" for r in levels):
            counts["upright"]+=1
            counts["avoided"]+=all(r["shared"]["minUp"]<=0<r["independent"]["minUp"] for r in levels)
            counts["introduced"]+=all(r["independent"]["minUp"]<=0<r["shared"]["minUp"] for r in levels)
        counts["onsets"]+=len(matched(data))
        events.extend(observations(tag,data,controls))
    return dict(counts=dict(counts),comparisons={k:dict(v) for k,v in comparisons.items()},events=events,
                plannerMillis={k:(np.quantile(v,[.5,.95])*1000).tolist() for k,v in timings.items()})


def report():
    return {name:summarize(folder,controls,tags) for name,folder,controls,tags in suites()}


if __name__=="__main__":
    results=report()
    (ROOT/"group-report.json").write_text(json.dumps(results,indent=2,allow_nan=False),encoding="utf8")
    for name,data in results.items():
        print(name,data["counts"],data["comparisons"])
