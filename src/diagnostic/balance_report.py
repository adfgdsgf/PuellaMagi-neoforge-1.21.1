"""Replay the measured poses and travel runs without using species or bone names."""
from collections import Counter
from itertools import accumulate
from math import fsum, sqrt
import json
from balance import EPS, hull, load_ranges, signed_margin, span, capture_point, capture_region
from gait_profiles import DIR, ROOT, PIXEL, load

TOLERANCES=(PIXEL/2,PIXEL,2*PIXEL)
REPORT=ROOT/"balance-report.json"


def cubes(frame):
    parts={}
    for p in frame["parts"]:
        v=p["coords"]
        if len(v)%24:
            raise ValueError("unmatched box corners")
        parts[p["id"]]=[tuple(tuple(v[j:j+3]) for j in range(i,i+24,3))
                        for i in range(0,len(v),24)]
    return parts


def centroid(parts):
    # These are oriented boxes. A world-aligned bounding volume would change as a limb rotates.
    moments=[]
    for boxes in parts.values():
        for box in boxes:
            a,b,c=[tuple(q-p for p,q in zip(box[0],box[i])) for i in (1,2,4)]
            volume=abs(sum(a[i]*(b[(i+1)%3]*c[(i+2)%3]-b[(i+2)%3]*c[(i+1)%3]) for i in range(3)))
            if volume:
                moments.append((volume,*(volume*fsum(axis)/8 for axis in zip(*box))))
    total,x,y,z=map(fsum,zip(*moments))
    return (x/total,z/total),y/total


def clipped(box,level):
    """Project the cut of an oriented box with the ground contact band, including edge crossings."""
    for i,(x,y,z) in enumerate(box):
        if y<=level:
            yield x,z
            for bit in (1,2,4):
                u,v,w=box[i^bit]
                if v>level:
                    f=(level-y)/(v-y)
                    yield x+(u-x)*f,z+(w-z)*f


def footprints(parts,groups,tolerance):
    boxes={g:[box for p in g.split("+") for box in parts[p]] for g in groups}
    # A common visual floor on the recorded grounded frame. Do not recenter after dropping a support.
    floor=min(y for shapes in boxes.values() for box in shapes for _,y,_ in box)
    return {k:hull(p for b in shapes for p in clipped(b,floor+tolerance)) for k,shapes in boxes.items()}


def combine(patches,removed):
    return hull(p for k,poly in patches.items() if k not in removed for p in poly)


def status(margin):
    if margin is None:
        return "no_contact"
    if abs(margin)<=EPS:
        return "edge"
    return "inside" if margin>0 else "outside"


def static(patches,point,height,gravity):
    poly=combine(patches,())
    margin=signed_margin(poly,point)
    omega=sqrt(gravity/height)
    interval=span(poly,point,(1/omega,0))
    # Test every possible lift without treating a leg count as a movement mode.
    after_lift={k:signed_margin(combine(patches,{k}),point) for k,v in patches.items() if v}
    return dict(margin=margin,status=status(margin),normal=load_ranges(patches,point),
                lateralVelocity=interval,afterLift=after_lift)


def landings(patches,trial,point,height):
    if not trial["flights"]:
        return dict(status="no_drive")
    poly=combine(patches,())
    if not poly:
        return dict(status="no_contact")
    if any(f["outcome"]!="landed" for f in trial["flights"]):
        return dict(status="unresolved")
    # Assume the same stance is placed beneath the body at touchdown. Only horizontal
    # recovery is tested, not vertical impact tolerance or the controller's ability to aim.
    positions=[point]+[capture_point(point,(f["vx"],f["vz"]),height,trial["body"]["gravity"])
                       for f in trial["flights"]]
    margins=[signed_margin(poly,p) for p in positions]
    return dict(status=status(min(margins)),margins=margins)


def dynamic(polys,trial,point,height):
    # Each step uses one observed contact patch. Final contacts remain fixed in world space.
    body=trial["body"]
    gravity=body["gravity"]
    start=capture_point(point,(0,body["velocity"][0]),height,gravity)
    if not trial["grounded"] or trial["collided"]:
        return dict(status="outside_ground_model")
    missing=sum(not p for p in polys)
    if missing:
        return dict(status="contact_gap",missing=missing)
    positions=accumulate(trial["forward"],initial=0.)
    world=[tuple((x,z+offset) for x,z in poly) for poly,offset in zip(polys,positions,strict=True)]
    region=capture_region(((1.,p) for p in world[:-1]),world[-1],height,gravity)
    margin=signed_margin(region,start)
    return dict(status=status(margin),margin=margin)


def summarize(values):
    states={s["status"] for s in values}
    return next(iter(states)) if len(states)==1 else "sensitive"


def evaluate(sample,profile,frames):
    rest=cubes(frames["idle"][0])
    walk=list(map(cubes,frames["walk"]))
    body=sample["trials"][0]["body"]
    centers={"box":((0.,0.),body["height"]/2),"volume":centroid(rest)}
    if any(h<=0 for _,h in centers.values()) or body["gravity"]<=0:
        raise ValueError("invalid pendulum")
    profiles=profile["drives"]
    contacts=[(footprints(rest,profiles,band),[footprints(f,profiles,band) for f in walk])
              for band in TOLERANCES]
    cases=[]
    for trial in sample["trials"]:
        removed=set(trial["removed"])
        if trial["condition"]=="continuous":
            continue
        variants=[]
        for band,(static_patches,sequence) in zip(TOLERANCES,contacts):
            support={k:v for k,v in static_patches.items() if k not in removed}
            surfaces=[combine(p,removed) for p in sequence]
            for model,(point,height) in centers.items():
                standing=static(support,point,height,body["gravity"])
                moving=dynamic(surfaces,trial,point,height)
                hopping=landings(support,trial,point,height)
                variants.append(dict(band=band,model=model,standing=standing,moving=moving,hopping=hopping))
        cases.append(dict(condition=trial["condition"],lost=sorted(removed),variants=variants,
                          standing=summarize(t["standing"] for t in variants),
                          moving=summarize(t["moving"] for t in variants),
                          hopping=summarize(t["hopping"] for t in variants),
                          jumps=trial["flights"]))
    # Keep observations even when a healthy control fails; do not attribute those failures to damage.
    intact=next(case for case in cases if case["condition"]=="intact")
    for case in cases:
        case["comparison"]={}
        for measure in ("standing","moving","hopping"):
            if intact[measure]!="inside":
                result="unresolved_control"
            elif case[measure]=="inside":
                result="retained"
            elif case[measure]=="outside":
                result="outside"
            else:
                result=case[measure]
            case["comparison"][measure]=result
    return dict(centers=centers,gravity=body["gravity"],cases=cases)


def collect():
    source={e["type"]:e["detail"] for e in load("catalog",DIR) if e["result"]=="sampled"}
    profiles={(p["type"],p["run"]):p for p in load("profiles",ROOT)}
    audit=load("gait-audit",ROOT)
    report={name:dict(status=row["result"],runs={}) for name,row in audit.items()}
    for row in load("travel",ROOT):
        kind,i=row["type"],row["run"]
        if row.get("error"):
            raise ValueError(row["error"])
        frames=load(source[kind],DIR/f"run-{i}")
        seq={mode:[f for f in frames if f["input"]==mode] for mode in ("idle","walk")}
        result=evaluate(row,profiles[kind,i],seq)
        result["names"]=audit[kind]["runs"][i-1]["names"]
        report[kind]["runs"][i]=result
    return report


if __name__=="__main__":
    data=collect()
    REPORT.write_text(json.dumps(data,ensure_ascii=False,allow_nan=False),encoding="utf8")
    cases=[t for m in data.values() for r in m["runs"].values() for t in r["cases"]]
    for metric in ("standing","moving","hopping"):
        print(metric,dict(Counter(c[metric] for c in cases)))
