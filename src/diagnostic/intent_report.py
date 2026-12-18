"""Separate target choice, stability on replay, environmental sensitivity and controller ablations."""
from collections import Counter
import json
from intent_generalization import TURNS
from intent_blind import BLIND
from intent_replay import REPLAY
from infer import PIXEL
from intent_paths import RESULT
from intent_review import REVIEW
from intent_trial import key, subjects, load, ROOT, DEST


def fixed_opening(tag,axis,sign):
    matches=[t for t in load(tag,BLIND) if (t["axis"],t["sign"])==(axis,sign)]
    assert sorted(t["refine"] for t in matches)==[1,2]
    return any(t["success"] for t in matches)


def synchronized(tag,axis,sign):
    rows=[t for t in load(tag,REPLAY) if (t["axis"],t["sign"])==(axis,sign)]
    assert sorted(t["refine"] for t in rows)==[1,2]
    return dict(changed=all(t["changed"] for t in rows),
                both=all(t["phaseControl"]["success"] for t in rows),
                either=any(t["phaseControl"]["success"] for t in rows),
                freeDrift=max((t["freeDrift"] for t in rows if t["freeDrift"] is not None),default=None))


def summarize(subject):
    tag=key(subject)
    calibration=load(tag,DEST)
    path=load(tag,RESULT)
    result=dict(kind=calibration["kind"],entry=calibration["entry"],run=calibration["run"],
                status=path["status"],groups=calibration["groups"],tests=[])
    if path["status"]!="ready":
        return result
    for axis,runs in path["runs"].items():
        for trial in runs:
            record=dict(axis=axis,sign=trial["sign"],initial=trial["success"],
                        distances=[p["distance"] for p in trial["phases"]])
            if trial["success"]:
                rows=[r for r in load(tag,REVIEW) if (r["axis"],r["sign"])==(axis,trial["sign"])]
                assert sorted(r["refine"] for r in rows)==[1,2]
                record.update(confirmed=all(r["confirmed"] for r in rows),
                   fixedPhase=all(r["originalPhase"]["success"] for r in rows),
                   fixedEstimate=all(r["noUpdate"]["success"] for r in rows),
                   surfaces={str(surface["friction"]):all(p["friction"][i]["success"] for p in rows)
                             for i,surface in enumerate(rows[0]["friction"])},
                   minAdvantage=min(r["advantage"] for r in rows),
                   maxSmoothDrift=max(r["freeDrift"] for r in rows),
                   steps=[dict(family=r["family"],contact=r["grounded"],drift=r["drift"],delta=r["delta"])
                          for r in rows[-1]["records"]])
                if record["confirmed"]:
                    record["blind"]=fixed_opening(tag,axis,trial["sign"])
                    record["confirmed"]=not record["blind"]
                    if record["confirmed"]:
                        record["matched"]=synchronized(tag,axis,trial["sign"])
            result["tests"].append(record)
    if any(t["initial"] for t in result["tests"]):
        turns=load(tag,TURNS)
        result["turns"]=[]
        for side in (-1,1):
            subset=[r for r in turns if r["side"]==side]
            assert sorted(r["refine"] for r in subset)==[1,2]
            both=all(r["score"]["success"] and not r["held"]["success"] for r in subset)
            blind=both and fixed_opening(tag,"turn",side)
            paired=synchronized(tag,"turn",side) if both and not blind else None
            result["turns"].append(dict(side=side,held=any(r["held"]["success"] for r in subset),
                both=both,blind=blind,matched=paired,confirmed=paired is not None and paired["freeDrift"]<PIXEL))
    return result


if __name__=="__main__":
    report={key(s):summarize(s) for s in subjects()}
    (ROOT/"intent-report.json").write_text(json.dumps(report,indent=2,allow_nan=False),encoding="utf8")
    print(Counter(r["status"] for r in report.values()))
    tests=[t for r in report.values() for t in r["tests"]]
    confirmed=[t for t in tests if t.get("confirmed")]
    print("trials",len(tests),"initial",sum(t["initial"] for t in tests),"confirmed",len(confirmed))
    print("confirmed by axis",Counter(t["axis"] for t in confirmed))
    print("fixed phase",sum(t["fixedPhase"] for t in confirmed),
          "fixed estimate",sum(t["fixedEstimate"] for t in confirmed))
    print("both new surfaces",sum(all(t["surfaces"].values()) for t in confirmed))
    print("rephased",sum(t["matched"]["changed"] for t in confirmed),
          "lost both",sum(not t["matched"]["either"] for t in confirmed))
    turns=[t for r in report.values() for t in r.get("turns",[])]
    print("turns",len(turns),"both",sum(t["both"] for t in turns),"distinct",sum(t["confirmed"] for t in turns))
