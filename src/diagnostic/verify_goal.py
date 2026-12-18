"""Check intent isolation, matched input sets, second sampling and observable gait evidence."""
import json
from collections import Counter
import numpy as np
from infer import EPSILON, PIXEL
from pose_intervention import orientation
from goal_trial import Experiment, OUT, ROOT, BRANCHES, WINDOW, SEGMENTS, Request, load, tasks
from goal_report import report, totals
from goal_review import REVIEW, reorder
from goal_traction import GRIP
from goal_duration import LONG, selected


def check_choices(level):
    start=np.array(level["settled"]["center"])
    def sequence(steps,origin,passive=False):
        for step in steps:
            assert len(step["contacts"])==len(step["samples"])==WINDOW
            assert passive or step["index"]==np.argmin(step["costs"])
            samples=step["samples"]
            centers=np.array([p["center"] for p in samples])
            velocities=np.array([p["step"] for p in samples])
            actual=Request(np.array(step["request"])).error(origin,centers,velocities)
            assert abs(actual-step["costs"][step["index"]])<1e-12
            origin=centers[-1]
        return origin
    fork=sequence(level["prefix"],start)
    choices=level["branches"]
    assert len({s[0]["forecast"] for s in choices.values()})==1
    assert len({s[0]["index"] for s in choices.values()})==len({s[0]["hash"] for s in choices.values()})
    for branch in choices.values():
        sequence(branch,fork)
    sequence(level["passive"],fork,True)
    assert all(t["index"]==0 for t in level["passive"])
    if not level["groups"]:
        assert all(s["samples"]==b["samples"] for steps in choices.values()
                   for s,b in zip(steps,level["passive"],strict=True))


def signatures(level,branch):
    rows=level["prefix"]+level["branches"][branch]
    poses=[s for row in rows for s in row["samples"]]
    contacts=[c for row in rows for c in row["contacts"]]
    low=all(orientation(p["up"])=="z-" for p in poses)
    supported=all(not f["unloaded"] for f in contacts)
    # A fall is not evidence of takeoff. Leave classification out of the selection loop.
    flight=[]
    for i in range(1,len(poses)-1):
        if not contacts[i-1]["patches"] or contacts[i]["unloaded"]!=level["substeps"]:
            continue
        j=next((k for k in range(i+1,len(poses)) if contacts[k]["patches"]),None)
        if j is not None and poses[i-1]["step"][1]>0 and poses[j-1]["step"][1]<0:
            flight.append((i,j))
    return low and supported,flight


def verify():
    result=report()
    assert result==load("goal-report",ROOT)
    reduced={}
    repeated=Counter()
    grip=Counter()
    observed=Counter()
    drift=0.
    for task in tasks():
        tag,item,condition,removed=task
        data=load(tag,OUT)
        controls=load(tag,REVIEW)
        case=result[tag]
        flags=case["flags"]
        assert data["removed"]==list(removed)
        assert len(data["levels"])==len(controls["smooth"])==2
        assert data["levels"][1]["substeps"]==2*data["levels"][0]["substeps"]
        for level in data["levels"]:
            check_choices(level)
        drift=max(drift,max(max(r.values()) for r in controls["smooth"]))
        if "repeat" in controls:
            for name in ("both","steer","reverse","braking"):
                repeated[name]+=flags[name] and controls["repeat"]["flags"][name]
        if selected(task):
            reduced[tag]=load(tag,LONG)
            assert len(reduced[tag])==2
        if flags["steer"]:
            # Re-plan from scratch with the original frame stream removed.
            for refinement,level in enumerate(data["levels"],1):
                experiment=Experiment(task,refinement)
                experiment.search.repertoire=reorder(experiment)
                assert experiment.a.targets is None and experiment.run()==level
            pairs=load(tag,GRIP)
            for branch,sign in (("continue",1),("reverse",-1)):
                a,b=(r[branch] for r in pairs)
                for key in a["without"].keys() & b["without"].keys():
                    if all(r["without"][key]["retained"] and
                           sign*(r["actual"]-r["without"][key]["travel"])>PIXEL for r in (a,b)):
                        grip["lost"]+=1
                        gains=[sign*(r["without"][key]["adapted"]-r["without"][key]["travel"]) for r in (a,b)]
                        grip["regainedPixel"]+=min(gains)>PIXEL
                        grip["worsePixel"]+=max(gains)<-PIXEL
        if flags["reverse"]:
            observed["lowSupportedReverse"]+=all(signatures(r,"reverse")[0] for r in data["levels"])
        if condition=="single" and len(item[3])==2:
            observed["singleRemaining"]+=1
            observed["flight"]+=any(all(signatures(r,k)[1] for r in data["levels"]) for k in BRANCHES)
        observed["held"]+=flags["forward"] and all(
            row["outcomes"]["stop"]["excursions"]<PIXEL and
            row["outcomes"]["stop"]["finalSpeed"]*WINDOW*SEGMENTS<PIXEL for row in case["levels"])
    assert drift<PIXEL
    groups={k:totals(r for r in result.values() if r["condition"]==k) for k in ("intact","single","absent")}
    audit=dict(groups=groups,maxFreeDrift=drift,repeated=dict(repeated),grip=dict(grip),
               observed=dict(observed),extended=reduced)
    (ROOT/"goal-audit.json").write_text(json.dumps(audit,allow_nan=False,indent=2),encoding="utf8")
    print("PASS",len(result),"cases",drift,dict(repeated),dict(grip),dict(observed))


if __name__=="__main__":
    verify()
