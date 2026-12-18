"""Structural checks only. No species, bone or animation names decide a pass."""
import json
from collections import Counter
from itertools import groupby, combinations
from math import isclose
from gait_profiles import ROOT, load, EPSILON, rigid_groups


def checks():
    # Two rigidly joined pads, and a distant pad moving in phase about another pivot.
    poses=[]
    for x,z in ((1,0),(0,1),(-1,0)):
        def pad(pivot,height):
            return [pivot,height,0,pivot+x,height,z]
        poses.append({"a":pad(0,0),"b":pad(0,1),"c":pad(2,0)})
    for order in (list("abc"),list("cba")):
        groups=rigid_groups({"idle":[poses[0]],"walk":poses},order)
        assert {frozenset(g) for g in groups}=={frozenset("ab"),frozenset("c")}


def longest_gap(inputs):
    return max((len(list(seq)) for empty,seq in groupby(inputs,lambda v:v==0) if empty),default=0)


def summarize(result,drives):
    assert not result.get("error"),result
    trials=result["trials"]
    assert all(t["grounded"] and not t["collided"] for t in trials)
    refs={t["condition"]:t for t in trials if t["condition"] not in ("single","pair")}
    intact,coast=refs["intact"],refs["none"]
    assert intact["forward"]==refs["sham"]["forward"]
    assert not any(coast["inputs"])
    assert coast["forward"][0]>0 and coast["forward"][-1]<coast["forward"][0]
    base=sum(intact["forward"])-sum(coast["forward"])
    assert base>0
    expected={frozenset(k) for size in (1,2) for k in combinations(drives,size)}
    found=set()
    distances=[]
    for t in trials:
        command=t["inputs"]
        assert len(command)==len(t["forward"])==len(intact["inputs"])
        assert all(0<=v<=1 for v in command)
        if t["condition"] not in ("single","pair"):
            continue
        lost=frozenset(t["removed"])
        found.add(lost)
        for i,applied in enumerate(command):
            remaining=sum(v[i] for k,v in drives.items() if k not in lost)
            total=sum(v[i] for v in drives.values())
            assert isclose(applied,remaining/total if total else 0,abs_tol=1e-10)
        assert all(a-EPSILON<=b<=c+EPSILON for a,b,c in
                   zip(coast["forward"],t["forward"],intact["forward"]))
        distances.append(dict(lost=sorted(lost),distance=sum(t["forward"]),gap=longest_gap(command),
                              activeFraction=(sum(t["forward"])-sum(coast["forward"]))/base))
    assert expected==found and len(found)==len(distances)
    return dict(continuous=sum(refs["continuous"]["forward"]),healthy=sum(intact["forward"]),
                coast=sum(coast["forward"]),unresolvedPhases=intact["inputs"].count(0),losses=distances)


def verify():
    checks()
    audit=load("gait-audit",ROOT)
    profiles={(p["type"],p["run"]):p["drives"] for p in load("profiles",ROOT)}
    travel=load("travel",ROOT)
    assert len(travel)==len(profiles)
    assert {(s["type"],s["run"]) for s in travel}==profiles.keys()
    clips=load("animations",ROOT)
    report={}
    for kind,entry in audit.items():
        rows=clips["results"].get(kind,[])
        control=next((r for r in rows if r["name"]=="control"),None)
        stable=bool(control and control["response"]["action"]<=EPSILON**2 and kind not in clips["errors"])
        series={}
        for r in rows:
            if r["name"]=="control":
                continue
            mask=r["mask"]
            replay=r.get("replay")
            assert mask["leaks"]==mask["siblingsChanged"]==mask["restorationChanges"]==0
            if replay:
                assert replay["leaks"]==replay["unrelatedChanges"]==0
            state=r["response"]
            series[r["name"]]=dict(stable=stable,poseChanged=state["action"]>EPSILON**2,
                strideSignal=state["stride"]>EPSILON**2,combinedSignal=state["during"]>EPSILON**2,
                maskChecks=mask["visible"],replay=replay)
        report[kind]=dict(status=entry["result"],stable=stable,clips=series,runs={})
    for s in travel:
        kind,i=s["type"],s["run"]
        result=summarize(s,profiles[kind,i])
        result["parts"]=audit[kind]["runs"][i-1]["names"]
        report[kind]["runs"][i]=result
    (ROOT/"gait-report.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf8")
    print("profiles",len(travel),"travel",sum(len(s["trials"]) for s in travel))
    for mod in sorted({k.split(":")[0] for k in report}):
        selected=[r for k,r in report.items() if k.split(":")[0]==mod]
        print(mod,dict(Counter(r["status"] for r in selected)),"motion controls",
              sum(len(r["clips"]) for r in selected),"replays",
              sum(t["replay"]["observations"] for r in selected for t in r["clips"].values() if t["replay"]))


if __name__=="__main__":
    verify()
