"""Score measured contact changes and paired interventions. Never instruct the policy."""
import json
from collections import Counter
import numpy as np
from infer import EPSILON
from contact_trial import OUT, ROOT, load, tasks
from contact_events import probes
from intent_paths import AXES, sequence


def net(frame):
    return sum((np.array(p["push"]) for p in frame["patches"].values()),np.zeros(2))


def control(level,key,tick):
    test=level["tests"][key][str(tick)]
    dry=level["frames"][tick]
    return (key not in dry["patches"] and dry==test["free"] and test["dv"]==test["slipDv"])


def effect(level,key,tick):
    test=level["tests"][key][str(tick)]
    dry,free=level["frames"][tick],test["free"]
    patch=dry["patches"][key]
    support=free["patches"].get(key)
    if support is not None and any(support["push"]):
        raise ValueError("local friction was not removed")
    normal=np.array(test["dv"])[::2]
    smooth=np.array(test["slipDv"])[::2]
    initial=np.array(test["initial"])[::2]
    delta=normal-smooth
    # Solver-stage quadrature approximates impulse. Actual COM velocity is independently observed.
    residual=np.linalg.norm(normal-net(dry))+np.linalg.norm(smooth-net(free))
    push=np.array(patch["push"])
    length=np.linalg.norm(push)
    along=float(delta@push/length) if length else 0.
    return dict(load=patch["load"],retained=support is not None,impulse=float(length),
                delta=delta.tolist(),along=along,error=float(residual),
                speedGain=float(np.linalg.norm(initial+normal)-np.linalg.norm(initial+smooth)))


def exchange(level,key,start,end):
    # A release can coincide with unloading of the whole body. Check actual remaining load as well.
    def others(tick):
        return sum(p["load"] for k,p in level["frames"][tick]["patches"].items() if k!=key)
    between=np.mean([others(i) for i in range(start+1,end)])
    return float(between-max(others(start),others(end)))


def compare(levels,key,tick,goal):
    trials=[effect(level,key,tick) for level in levels]
    # Both force readings and both actual responses must agree in direction.
    a,b=trials
    resolved=(all(t["retained"] and t["along"]>max(EPSILON,t["error"]) for t in trials)
              and float(np.dot(a["delta"],b["delta"]))>0)
    out=dict(tick=tick,trials=trials,resolved=resolved)
    if resolved:
        def trend(values):
            if min(values)>EPSILON:
                return 1
            if max(values)<-EPSILON:
                return -1
            return 0
        out["speed"]=trend([t["speedGain"] for t in trials])
        if goal is not None:
            out["toward"]=trend([np.dot(t["delta"],goal) for t in trials])
    return out


def summarize(data,route):
    levels=data["levels"]
    first,second=levels
    assert first["steps"]*2==second["steps"]
    goals=sequence(AXES[route[1]],route[2]) if route is not None else None
    ticks=len(first["frames"])
    assert ticks==len(second["frames"])
    if goals:
        assert ticks%len(goals)==0
    matched=set(probes(first["frames"])) & set(probes(second["frames"]))
    changes=[{(c["start"],c["before"],c["end"],c["after"]) for c in r["changes"]} for r in levels]
    events=[]
    rejected=[]
    observations={}
    for key,start,end in sorted(matched):
        middle=(start+end)//2
        if not all(control(level,key,middle) for level in levels):
            rejected.append(dict(group=key,start=start,end=end))
            continue
        transfer=[exchange(r,key,start,end) for r in levels]
        events.append(dict(group=key,start=start,end=end,extraLoad=transfer))
        for tick in (start,end):
            if (key,tick) not in observations:
                goal=goals[tick*len(goals)//ticks] if goals else None
                result=compare(levels,key,tick,goal)
                observations[key,tick]=dict(group=key,**result)
    return dict(kind=data["kind"],mode=data["mode"],majorities=len(changes[0]&changes[1]),
                candidates=len(probes(first["frames"])),events=events,rejected=rejected,samples=list(observations.values()))


def report():
    return {tag:summarize(load(tag,OUT),route) for tag,_,route in tasks()}


def stats(rows):
    count=Counter()
    for row in rows:
        count["cases"]+=1
        count["majority"]+=bool(row["majorities"])
        count["candidates"]+=row["candidates"]
        count["rejected"]+=len(row["rejected"])
        count["relocated"]+=bool(row["events"])
        count["events"]+=len(row["events"])
        count["extraLoad"]+=sum(min(e["extraLoad"])>EPSILON for e in row["events"])
        count["samples"]+=len(row["samples"])
        seen=set()
        for t in row["samples"]:
            if t["resolved"]:
                seen.add((t["group"],t["tick"]))
                count["speed"+str(t["speed"])]+=1
                if "toward" in t:
                    count["toward"+str(t["toward"])]+=1
        count["response"]+=len(seen)
        count["reacting"]+=bool(seen)
        chain=[e for e in row["events"] if min(e["extraLoad"])>EPSILON and
               any((e["group"],e[k]) in seen for k in ("start","end"))]
        count["linked"]+=len(chain)
        count["linkedCases"]+=bool(chain)
    return dict(count)


if __name__=="__main__":
    results=report()
    (ROOT/"contact-report.json").write_text(json.dumps(results,indent=2,allow_nan=False),encoding="utf8")
    for mode in ("walk","intent"):
        print(mode,stats(r for r in results.values() if r["mode"]==mode))
