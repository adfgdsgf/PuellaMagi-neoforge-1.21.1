"""Extract anonymous rearward strokes from matched poses for the isolated travel experiment."""
from collections import Counter
from math import isfinite
from statistics import fmean
from math import dist
import json
from action_report import BUILD
from report import load, comparable
from infer import EPSILON, PIXEL, analyze

ROOT=BUILD/"body-gait"
DIR=ROOT/"evidence"

def stroke(idle,walk,key):
    # Track the same low corners as they move. Reselecting each frame changes the contact point mid-swing.
    rest=idle[0][key]
    floor=min(rest[1::3])
    bottom=[i for i in range(0,len(rest),3) if rest[i+1]<=floor+PIXEL]
    def path(f):
        return tuple(fmean(f[key][i+a] for i in bottom) for a in range(3))
    track=[tuple(v-w for v,w in zip(path(a),path(b))) for a,b in zip(walk,idle)]
    lo=min(v[1] for v in track)
    hi=max(v[1] for v in track)
    def low(p):
        return (hi-p[1])/(hi-lo) if hi-lo>EPSILON else 1.
    return [max(0,a[2]-b[2])*(low(a)+low(b))/2 for a,b in zip(track,track[1:])]


def rigid_groups(samples,keys):
    """Join only parts whose cross-corner distances survive the entire pose sequence."""
    frames=samples["idle"]+samples["walk"]

    def fixed(a,b):
        # The same phase is insufficient: diagonal feet can move in phase about different pivots.
        def points(v):
            return [tuple(v[i:i+3]) for i in range(0,len(v),3)]
        left,right=points(frames[0][a]),points(frames[0][b])
        ref=[dist(x,y) for x in left for y in right]
        for frame in frames[1:]:
            actual=(dist(x,y) for x in points(frame[a]) for y in points(frame[b]))
            if any(abs(x-y)>EPSILON for x,y in zip(ref,actual,strict=True)):
                return False
        return True

    groups=[]
    for k in sorted(keys):
        for g in groups:
            if all(fixed(k,p) for p in g):
                g.append(k)
                break
        else:
            groups.append([k])
    return groups


def profile(frames):
    samples={}
    for f in frames:
        seq=samples.setdefault(f["input"],[])
        if f["tick"]!=len(seq):
            raise ValueError("incomplete frames")
        seq.append({p["id"]:p["coords"] for p in f["parts"]})
    _,changed=comparable(samples)
    if changed:
        return {"status":"unstable geometry"}
    result=analyze(samples)
    sources=result["supports"]
    if not sources:
        return {"status":"no supports"}
    groups=rigid_groups(samples,sources)
    # Several cubes on one rigid foot must not buy extra propulsion.
    drives={"+".join(group):[fmean(v) for v in zip(*(stroke(samples["idle"],samples["walk"],k)
                                                       for k in group))] for group in groups}
    if not all(all(isfinite(v) and v>=0 for v in seq) and sum(seq)>EPSILON for seq in drives.values()):
        return {"status":"no rearward stroke"}
    # Names are for a separate audit. The solver gets only the anonymity-preserving profiles.
    names={p["id"]:p["label"] for p in frames[0]["parts"] if p["id"] in sources}
    return dict(status="measured",names=names,drives=drives)


def collect():
    report={}
    inputs=[]
    for row in load("catalog",DIR):
        kind=row["type"]
        if row["result"]=="nonMob":
            continue
        if row["result"]!="sampled":
            report[kind]=row
            continue
        runs=[profile(load(row["detail"],DIR/f"run-{i}")) for i in range(1,4)]
        states={r["status"] for r in runs}
        result=states.pop() if len(states)==1 else "varies"
        if result=="measured":
            if any(r["drives"].keys()!=runs[0]["drives"].keys() for r in runs):
                result="unstable support set"
            else:
                for i,r in enumerate(runs):
                    inputs.append(dict(type=kind,run=i+1,drives=r["drives"]))
        report[kind]=dict(result=result,runs=runs)
    (ROOT/"profiles.json").write_text(json.dumps(inputs),encoding="utf8")
    (ROOT/"gait-audit.json").write_text(json.dumps(report,indent=2,ensure_ascii=False),encoding="utf8")
    return report


if __name__=="__main__":
    results=collect()
    for name,entry in results.items():
        print(name,entry["result"],list(entry.get("runs",[{}])[0].get("names",{}).values()))
    print(Counter(r["result"] for r in results.values()))
