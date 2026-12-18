"""Compare local render transforms and observed server actions. No geometry names in decisions."""
from collections import Counter, defaultdict
import json
from action_report import FRAMES, ACTIONS, link_events

MODELS=FRAMES/"attachments"/"parts.json"
TRIALS=ACTIONS.parent/"parts"
OUTPUT=ACTIONS.parent/"part-report.json"


def attachments(poses):
    observations=defaultdict(list)
    for pose in poses:
        base=pose["baseline"]["items"]
        stable=base==pose["restored"]["items"]
        for side,matrix in base.items():
            # A reversible displacement must affect precisely one source for this side.
            matches=[r["source"] for r in pose["shifts"] if r["items"].get(side)!=matrix]
            complete=all(r["applications"] and r["items"].keys()==base.keys() for r in pose["shifts"])
            observations[side].append(matches[0] if stable and complete and len(matches)==1 else None)
    bindings={}
    for side,ids in observations.items():
        if len(ids)>1 and len(set(ids))==1 and ids[0] is not None:
            bindings[side]=ids[0]
    # Shared transforms are ambiguous, never break ties using names.
    return {side:i for side,i in bindings.items() if list(bindings.values()).count(i)==1}


def phase(actions,events):
    uses=[]
    launches=confirmed=hits=direct=early=0
    for action in actions:
        event=events[action["index"]]
        if action["kind"]=="using":
            uses.append((event["arm"],event["token"]))
        if action["kind"]=="damage":
            direct+=1
        if action["kind"]!="launch":
            continue
        launches+=1
        if not uses:
            early+=1
        # The last fresh use and a read in the exact launch invocation must agree.
        elif uses[-1] in action.get("itemReads",[]):
            confirmed+=1
            hits+=int(any(events[i]["kind"]=="damage" for i in action["outcomes"]))
    return dict(uses=uses,launches=launches,confirmed=confirmed,hits=hits,direct=direct,
                beforeNewUse=early)


def measure(row,model,bindings):
    trace=row["trace"]
    hands=trace["hands"]
    first=hands["changes"][0]["grip"]
    if trace["state"]!=model["state"] or first["items"]!=model["hands"]:
        raise ValueError("different initial loadouts")
    linked=link_events(trace)
    events=trace["events"]
    boundary=hands["boundary"]
    before,after=[phase([a for a in linked["actions"] if (a["index"]<boundary)==prior],events)
                  for prior in (True,False)]
    side=row["setting"].get("side")
    prior=before["uses"][-1] if before["uses"] else None
    current=after["uses"][0] if after["uses"] else None
    switched=bool(prior and current and prior[0]!=current[0])
    changed=any((first["main"] and first["main"]==c["grip"]["off"]) or
                (first["off"] and first["off"]==c["grip"]["main"]) for c in hands["changes"])
    blocked=[e["arm"] for e in events[boundary:] if e["kind"]=="blocked"]
    if len(blocked)!=row["probe"]["interceptions"] or any(s!=side for s in blocked):
        raise ValueError("wrong intervention side")
    same=switched and bool(prior[1]) and prior[1]==current[1]
    def original(arm):
        return first["main"] if first["dominant"]==arm else first["off"]
    spare=bool(switched and not same and current[1] and current[1]==original(current[0])
               and prior[1] and prior[1]==original(prior[0]))
    return dict(side=side,source=bindings.get(side),before=before,after=after,
                status=row["probe"]["status"],active=hands.get("activeAtBoundary"),
                switched=switched,sameItem=same,usedSpare=spare,movedStack=changed,
                unmatched=linked["counts"].get("unmatched",0))


def analyze(series,model):
    bindings=attachments(model["poses"])
    pairs=defaultdict(dict)
    stats=defaultdict(Counter)
    for row in series["rounds"]:
        s=row["setting"]
        side=s.get("side")
        dominant=row["trace"]["state"]["hand"]
        key=s["mode"]+("_MAIN" if side==dominant else "_OFF" if side else "")
        group=pairs[s["pair"]]
        if key in group:
            raise ValueError("duplicate observation")
        group[key]=measure(row,model,bindings)
    for group in pairs.values():
        for key,m in group.items():
            counts=stats[key]
            counts[m["status"]]+=1
            if m["status"] not in ("applied","reference"):
                continue
            for field in ("switched","sameItem","usedSpare","movedStack"):
                counts[field]+=int(m[field])
            for field in ("launches","confirmed","hits","direct","beforeNewUse"):
                counts[field]+=int(m["after"][field]>0)
            # Only call it a paired change when neither control already changed sides.
            if not m["source"] or not m["usedSpare"]:
                continue
            if m["before"]["uses"][-1][0]!=m["side"] or m["after"]["uses"][0][0] not in bindings:
                continue
            controls=[group[k] for k in ("CONTROL","REPEAT")]
            if all(c["before"]["uses"] and c["after"]["uses"] and not c["switched"] and
                   c["before"]["uses"][-1][0]==m["side"] for c in controls):
                counts["pairedSpare"]+=1
    return dict(bindings=bindings,stats=stats,pairs=pairs)


def collect():
    models=json.loads(MODELS.read_text(encoding="utf8"))
    results={}
    batches=set()
    for label,model in models.items():
        series=json.loads((TRIALS/(label+".json")).read_text(encoding="utf8"))
        batches.add(series["batch"])
        results[label]=analyze(series,model)
    if len(batches)!=1:
        raise ValueError("missing or mixed server batches")
    return dict(batch=batches.pop(),results=results)


if __name__=="__main__":
    report=collect()
    OUTPUT.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf8")
    print(len(report["results"]),"series",OUTPUT)
