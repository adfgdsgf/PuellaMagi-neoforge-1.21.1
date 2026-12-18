"""Use realized motion and frozen-command replays, not predicted cost, as outcome evidence."""
from collections import Counter
import json
import numpy as np
from group_report import response
from horizon_replay import REPLAY, common
from horizon_trial import OUT, MODES, WINDOW, inputs
from intent_trial import ROOT, load
from pose_intervention import orientation
from infer import EPSILON, PIXEL


def comparison(values,tolerance=EPSILON):
    if min(values)>tolerance:
        return "better"
    if max(values)<-tolerance:
        return "worse"
    return "unclear"


def is_upright(levels):
    return all(orientation(r["startUp"])=="y+" for r in levels)


def compare(rows,mode):
    counts=Counter()
    metrics={}
    times=[]
    for row in rows:
        levels=row["levels"]
        counts["cases"]+=1
        counts["adjusted"]+=all(any(any(p) for p in r[mode]["phases"]) for r in levels)
        counts["changed"]+=all(not np.allclose(r["one"]["phases"],r[mode]["phases"],
                                                atol=EPSILON,rtol=0) for r in levels)
        if is_upright(levels):
            counts["upright"]+=1
            counts["avoided"]+=all(r["one"]["minUp"]<=0<r[mode]["minUp"] for r in levels)
            counts["introduced"]+=all(r[mode]["minUp"]<=0<r["one"]["minUp"] for r in levels)
        for name in ("material","errors","final","peakTilt","inclination","cost"):
            gains=[response(level,name,"one",mode) for level in levels]
            counter=metrics.setdefault(name,Counter())
            counter[comparison(gains)]+=1
            if name=="final":
                counter[comparison(gains,PIXEL)+"Pixel"]+=1
        if row["mode"]=="route":
            for name,sign in (("progress",1),("side",-1)):
                gains=[sign*(level[mode][name]-level["one"][name]) for level in levels]
                scores=metrics.setdefault(name,Counter())
                scores[comparison(gains)]+=1
                scores[comparison(gains,PIXEL)+"Pixel"]+=1
        for level in levels:
            counts["steps"]+=level[mode]["forecasts"]
            counts["baselineSteps"]+=level["one"]["forecasts"]
            times.append(sum(level[mode]["seconds"]))
    return dict(counts=dict(counts),metrics={k:dict(v) for k,v in metrics.items()},
                medianSecondsPerSequence=float(np.median(times)))


def contact_pairs(pair):
    maps=[{(c["tick"],c["group"]):c for c in p["contacts"]} for p in pair]
    for tick,key in sorted(maps[0].keys() & maps[1].keys()):
        checks=[m[tick,key] for m in maps]
        supported=all(c["check"] and c["delta"][1]>EPSILON for c in checks)
        yield dict(tick=tick,group=key,supported=supported,
                   descending=supported and all(c["incoming"][1]<-EPSILON for c in checks),
                   upright=all(orientation(c["up"])=="y+" for c in checks),
                   upward=[c["delta"][1] for c in checks])


def counterfactuals(data):
    counts=Counter()
    contacts=[]
    for tag,row in data.items():
        ticks=common(row)
        levels=load(tag,REPLAY)
        counts["cases"]+=bool(ticks)
        counts["decisions"]+=len(ticks)
        gained=False
        for tick,low,high in zip(ticks,*levels,strict=True):
            assert tick==low["tick"]==high["tick"]
            result=comparison([low["advantage"],high["advantage"]])
            counts[result]+=1
            gained|=result=="better"
            for contact in contact_pairs((low,high)):
                contacts.append(dict(tag=tag,decision=tick,result=result,**contact))
        counts["casesWithGain"]+=gained
    # The same physical event can lie within several overlapping decision windows.
    counts["distinctOnsets"]=len({(o["tag"],o["tick"],o["group"]) for o in contacts})
    return dict(counts=dict(counts),contacts=contacts)


def report():
    result={}
    for mode in ("walk","route"):
        data={tag:load(tag,OUT) for tag,_,route in inputs() if (route is None)==(mode=="walk")}
        group={k:compare(data.values(),k) for k in MODES}
        group["counterfactuals"]=counterfactuals(data)
        if mode=="walk":
            upright=[r for r in data.values() if is_upright(r["levels"])]
            group["upright"]={k:compare(upright,k) for k in MODES[1:]}
        result[mode]=group
    return dict(window=WINDOW,groups=result)


if __name__=="__main__":
    result=report()
    (ROOT/"horizon-report.json").write_text(json.dumps(result,allow_nan=False,indent=2),encoding="utf8")
    for name,group in result["groups"].items():
        print(name,group["counterfactuals"]["counts"])
        for mode in MODES[1:]:
            print(mode,group[mode]["counts"],group[mode]["metrics"]["material"])
