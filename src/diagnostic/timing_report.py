"""Separate instantaneous improvement, tracking over time, final position and actual orientation."""
import json
from collections import Counter
import numpy as np
from infer import EPSILON, PIXEL
from pose_intervention import orientation
from intent_trial import ROOT, load
from timing_material import location
import timing_surface
import timing_trial
import timing_walk


def suites():
    for group,module,folder in (("local",timing_trial,timing_trial.TIMING),
                                ("floor",timing_surface,timing_surface.SURFACE)):
        tags=[item[0] for item in module.inputs()]
        yield group,"center",folder,tags
        yield group,"material",location(folder),tags
    tags=[t[0] for t in timing_walk.inputs()]
    yield "walk","material",timing_walk.WALK,tags
    # Intact geometry does not imply an upright initial posture after free settling.
    upright=[tag for tag,pair in pairs(timing_walk.WALK,tags)
             if all(orientation(t["startUp"])=="y+" for t in pair)]
    if upright:
        yield "upright","material",timing_walk.WALK,upright


def pairs(folder,tags):
    for tag in tags:
        low,high=load(tag,folder)
        for pair in zip(low,high,strict=True):
            a,b=pair
            assert all(a[k]==b[k] for k in ("group","tick","offset","active"))
            yield tag,pair


def values(trial,mode):
    outcome=trial[mode]
    errors=np.array(outcome["errors"][trial["offset"]+1:])
    return dict(next=float(errors[0]),rms=float(np.sqrt(np.mean(errors**2))),
                final=outcome["final"],tilt=outcome["peakTilt"],cost=outcome["cost"])


def gain(trial):
    base,live=values(trial,"fixed"),values(trial,"live")
    return {k:v-live[k] for k,v in base.items()}


def summarize(folder,tags):
    trials=Counter()
    scores={}
    times=[[],[]]
    for tag,pair in pairs(folder,tags):
        trials["tested"]+=1
        sample=pair[0]
        deadline=sample["active"]-1
        start=sample["offset"]+1
        if start>=deadline:
            trials["pastWindow"]+=1
            continue
        trials["eligible"]+=1
        trials["adjusted"]+=all(any(t["decisions"]) for t in pair)
        trials["sameCommand"]+=sample["command"]==pair[1]["command"]
        trials["disturbed"]+=all(max(t["fixed"]["errors"])>EPSILON for t in pair)
        for i,t in enumerate(pair):
            times[i].extend(t["seconds"][start:deadline])
        # In both resolutions the same intervention must change the result in the same direction.
        comparisons=[gain(t) for t in pair]
        for name in comparisons[0]:
            gains=[g[name] for g in comparisons]
            row=scores.setdefault(name,Counter())
            if min(gains)>EPSILON:
                row["better"]+=1
            elif max(gains)<-EPSILON:
                row["worse"]+=1
            else:
                row["unclear"]+=1
            if name=="final":
                row["betterPixel"]+=min(gains)>PIXEL
                row["worsePixel"]+=max(gains)<-PIXEL
        if "referenceUp" in sample:
            trials["referenceOverturned"]+=all(t["referenceUp"]<=0 for t in pair)
        for kind in ("fixed","live"):
            trials[kind+"Overturned"]+=all(t[kind]["minUp"]<=0 for t in pair)
        trials["avoided"]+=all(t["fixed"]["minUp"]<=0<t["live"]["minUp"] for t in pair)
        trials["introduced"]+=all(t["live"]["minUp"]<=0<t["fixed"]["minUp"] for t in pair)
    return dict(counts=dict(trials),scores={k:dict(v) for k,v in scores.items()},
                plannerMillis=[(1000*np.quantile(v,[.5,.95])).tolist() for v in times])


def report():
    return {group+"-"+metric:summarize(folder,tags) for group,metric,folder,tags in suites()}


if __name__=="__main__":
    summary=report()
    (ROOT/"timing-report.json").write_text(json.dumps(summary,allow_nan=False,indent=2),encoding="utf8")
    for name,data in summary.items():
        print(name,data["counts"],data["scores"],data["plannerMillis"])
