"""Separate the drop, pose after settling, net drift and evidence of sustained motion."""
from collections import Counter
import json
from pose_review import REVIEW, RAW, cases, load, motion, ROOT
from pose_intervention import orientation, consistent
from infer import PIXEL

REPORT=ROOT/"posture-report.json"


def summarize(obs):
    state=obs["settled"]
    pose=dict(entry=obs["speed"],axis=orientation(state["up"]),up=state["up"],
              height=state["center"][1],residual=state["residualSpeed"],contacts=list(state["loads"]))
    if "walk" in obs:
        pose.update(motion(obs),grounded=obs["walk"]["grounded"],endAxis=orientation(obs["walk"]["up"]),
                    contactTicks=obs["walk"]["contacts"])
    return pose


def evaluate(kind,run,label,interventions):
    tag=f"{label}-{run}"
    source=load(tag,RAW)
    if "error" in source:
        return dict(error=source["error"])
    controls={}
    removals=[]
    for trial in source["trials"]:
        if trial["condition"]=="intact":
            controls={o["speed"]:summarize(o) for o in trial["observations"]}
        elif trial["condition"]=="single":
            removals.append(dict(lost=trial["removed"],**summarize(trial["observations"][0])))
        else:
            outcomes=trial["observations"]
            lost=trial["removed"]
    rows=[]
    for obs in outcomes:
        if not obs["friction"]:
            continue
        pre=controls[obs["speed"]]
        measured=summarize(obs)
        row=dict(intact=pre,removed=measured,passiveChange=pre["axis"]!=measured["axis"])
        rows.append(row)
        if not measured["direction"]:
            row["status"]="no_sustained_signal"
            continue
        review=load(tag,REVIEW)
        tests=[test for test in review["cases"] if test["speed"]==obs["speed"]]
        row["precision"]=tests
        if not consistent(obs,review,obs["speed"]):
            row["status"]="inconclusive_precision"
            continue
        replay=[t for t in interventions if (t["kind"],t["run"],t["speed"])==(kind,run,obs["speed"])]
        if not replay:
            row["status"]="orientation_changed_or_not_prone"
            continue
        if len(replay)!=len(tests):
            raise ValueError("missing intervention control")
        row["replay"]=replay
        if any(set(r["axes"])!={"z-"} for r in replay):
            row["status"]="reoriented"
        elif any(not r["keys"] or abs(r["neutral"]["net"][2])>=PIXEL for r in replay):
            row["status"]="contact_motion_unresolved"
        elif any(q["metrics"]["direction"]!=measured["direction"] or set(q["axes"])!={"z-"}
                 for r in replay for q in r["sensitivity"]):
            row["status"]="surface_sensitive"
        else:
            row["status"]="positive_z" if measured["direction"]>0 else "negative_z"
    return dict(names=source["audit"],single=removals,lost=lost,pairs=rows)


if __name__=="__main__":
    interventions=load("contact-interventions",ROOT)
    result={}
    for kind,label,run,_,_ in cases():
        result.setdefault(kind,{})[run]=evaluate(kind,run,label,interventions)
    REPORT.write_text(json.dumps(result,ensure_ascii=False,indent=2,allow_nan=False),encoding="utf8")
    series=[r for runs in result.values() for r in runs.values()]
    rows=[pair for r in series for pair in r.get("pairs",[])]
    print(len(series),"runs",len(rows),"paired",Counter(r.get("error") for r in series))
    print(Counter(p["status"] for p in rows))
    print(Counter((p["intact"]["axis"],p["removed"]["axis"]) for p in rows))
