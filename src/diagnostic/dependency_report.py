"""Paired observations only. A negative result is limited to the sampled time window."""
from collections import Counter, defaultdict
import json
from action_report import ACTIONS, link_events

ROOT=ACTIONS.parent
RAW=ROOT/"dependencies"
REPORT=ROOT/"dependency-report.json"
METRICS=("launch","contactShots","damage","direct","swing","using","jump",
         "horizontalPath","ascent","approach")


def measure(row):
    trace=row["trace"]
    linked=link_events(trace)
    counts=Counter(linked["counts"])
    goals=set()
    for action in linked["actions"]:
        # link_events retains projectile damage on the original launch.
        if action["kind"]=="damage":
            counts["direct"]+=1
        if action["kind"] in ("launch","damage") and action["invocation"]:
            goals.add(action["invocation"]["goal"])
    counts.update({k:trace[k] for k in ("horizontalPath","ascent","approach")})
    return dict(state=trace["state"],position=row["position"],probe=row["probe"],
                values={k:counts[k] for k in METRICS},sources=sorted(goals),
                usingHands=sorted({event["hand"] for event in trace["events"] if event["kind"]=="using"}),
                unmatched=counts["unmatched"])


def compare(reference,repeat,test,metric):
    if test["probe"]["status"]!="applied":
        return "untested"
    before=reference["values"][metric]>0
    if before!=(repeat["values"][metric]>0):
        return "unstable"
    after=test["values"][metric]>0
    if before:
        return "retained" if after else "missing"
    return "appeared" if after else "absent"


def route(reference,repeat,test):
    """Only compare observed source sets. A surviving attack may have a different source."""
    if test["probe"]["status"]!="applied":
        return "untested"
    if reference["sources"]!=repeat["sources"]:
        return "unstable"
    if not reference["sources"]:
        return "no_reference"
    if not test["sources"]:
        if test["values"]["launch"] or test["values"]["direct"]:
            return "unattributed"
        return "not_observed"
    if set(test["sources"]).isdisjoint(reference["sources"]):
        return "alternative"
    return "shared"


def paired(rows):
    groups=defaultdict(dict)
    for row in rows:
        s=row["setting"]
        group=groups[s["start"],s["pair"]]
        if s["mode"] in group:
            raise ValueError("duplicate trial")
        group[s["mode"]]=measure(row)
    results=defaultdict(list)
    for (start,pair),group in sorted(groups.items()):
        base,repeat=group["CONTROL"],group["REPEAT"]
        obs=base["position"]
        if obs["overlapping"] or obs["inReach"]!=(start=="NEAR"):
            raise ValueError(f"invalid starting distance: {obs}")
        for mode,trial in group.items():
            if (trial["position"]!=obs or trial["probe"]["before"]!=base["probe"]["before"]
                    or any(trial["state"][k]!=base["state"][k] for k in ("actor","hand"))):
                raise ValueError("unpaired starting conditions")
            if mode in ("CONTROL","REPEAT"):
                continue
            trial["comparison"]={k:compare(base,repeat,trial,k) for k in METRICS}
            trial["route"]=route(base,repeat,trial)
        results[start].append(dict(pair=pair,trials=group))
    return results


def aggregate(groups):
    summary={}
    for start,series in groups.items():
        modes=series[0]["trials"].keys()
        if any(row["trials"].keys()!=modes for row in series):
            raise ValueError("incomplete series")
        summary[start]={}
        for mode in modes:
            trials=[r["trials"][mode] for r in series]
            summary[start][mode]=dict(
                status=dict(Counter(t["probe"]["status"] for t in trials)),
                routes=dict(Counter(t["route"] for t in trials if "route" in t)),
                observed={k:sum(t["values"][k]>0 for t in trials) for k in METRICS},
                comparison={k:dict(Counter(t["comparison"][k] for t in trials if "comparison" in t))
                            for k in METRICS})
    return summary


def collect(folder):
    results={}
    batches=set()
    for path in sorted(folder.glob("*.json")):
        data=json.loads(path.read_text(encoding="utf8"))
        batches.add(data["batch"])
        groups=paired(data["rounds"])
        results[path.stem]=dict(pairs=groups,summary=aggregate(groups))
    if len(batches)!=1:
        raise ValueError("missing or mixed batches")
    return dict(batch=batches.pop(),results=results)


if __name__=="__main__":
    report=collect(RAW)
    REPORT.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf8")
    total=sum(len(pair["trials"]) for r in report["results"].values()
              for rows in r["pairs"].values() for pair in rows)
    print(len(report["results"]),"series",total,"rounds",REPORT)
