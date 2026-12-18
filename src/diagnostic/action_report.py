"""Join scoped AI observations, projectile lifetimes and render controls without species rules."""
from collections import Counter, defaultdict
from pathlib import Path
import json
from report import derive, load

BUILD=Path(__file__).resolve().parents[2]/"build"
FRAMES=BUILD/"body-validation"/"evidence"
ACTIONS=BUILD/"body-actions"/"evidence"


def summarize(model, trial):
    if model["state"]!=trial["state"]:
        raise ValueError("actor, main arm or equipment mismatch")
    return link_events(trial,model["attachments"])


def link_events(trial,attachments=None):
    events=trial["events"]
    observed=Counter()
    actions=[]
    launched={}
    reads=defaultdict(set)
    tokens=defaultdict(set)
    for index,event in enumerate(events):
        kind=event["kind"]
        observed[kind]+=1
        scope=event.get("invocation")
        key=(event["time"],scope["id"],scope["goal"]) if scope else None
        projectile=event.get("projectile")
        if kind=="read" and scope:
            reads[key].add((event["hand"],event["detail"]))
            if event.get("token"):
                tokens[key].add((event["arm"],event["token"]))
        if kind in {"damage","impact"} and projectile is not None:
            if projectile in launched:
                launched[projectile]["outcomes"].append(index)
            else:
                observed["unmatched"]+=1
            continue
        if kind not in {"launch","swing","using","damage"}:
            continue
        # Only evidence preceding this action within this exact call is eligible.
        items=sorted(reads.get(key,()))
        held=("MAIN_HAND",trial["state"]["item"]) in items
        action=dict(index=index,kind=kind,invocation=scope,reads=items,outcomes=[])
        if key in tokens:
            action["itemReads"]=sorted(tokens[key])
        if attachments is not None and held and trial["state"]["item"]!="minecraft:air":
            # Only a candidate. The independent pose run cannot establish necessity.
            action["attachmentCandidates"]={mode:[i for i in ids if i>0]
                    for mode,ids in attachments.items() if any(i>0 for i in ids)}
        if kind=="launch":
            if projectile is None or projectile in launched:
                raise ValueError("missing or duplicate projectile id")
            launched[projectile]=action
        actions.append(action)
    for action in launched.values():
        outcomes=[events[i] for i in action["outcomes"]]
        if any(e["kind"]=="impact" and e["detail"]=="target" for e in outcomes):
            observed["contactShots"]+=1
        if any(e["kind"]=="damage" for e in outcomes):
            observed["damagingShots"]+=1
    return dict(counts=dict(observed),actions=actions)


def collect():
    models=defaultdict(list)
    for folder in sorted(FRAMES.glob("run-*")):
        for row in load("server",folder):
            models[row["scenario"]].append(derive(row,folder))
    results={}
    for label,series in models.items():
        if not all(m["state"]==series[0]["state"] for m in series):
            raise ValueError(f"equipment varied between poses: {label}")
        trials=load(label,ACTIONS) if (ACTIONS/(label+".json")).exists() else []
        # These are independent experiments. Only attach mappings stable across all pose runs.
        bindings=[m["attachments"] for m in series]
        common={mode:ids for mode,ids in bindings[0].items() if all(b.get(mode)==ids for b in bindings)}
        reference=dict(state=series[0]["state"],attachments=common)
        results[label]=dict(models=series,trials=[summarize(reference,r) for r in trials])
    return results


if __name__=="__main__":
    data=collect()
    for name,entry in data.items():
        counts=Counter()
        for r in entry["trials"]:
            counts.update(r["counts"])
        print(name,[len(s["supports"]) if s["supports"] is not None else None for s in entry["models"]],dict(counts))
    print("frames",sum(r["frames"] for s in data.values() for r in s["models"]),
          "trials",sum(len(s["trials"]) for s in data.values()))
    (FRAMES/"combined.json").write_text(json.dumps(data,ensure_ascii=False,indent=2),encoding="utf8")
