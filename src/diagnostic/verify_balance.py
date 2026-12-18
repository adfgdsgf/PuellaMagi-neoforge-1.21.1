"""Analytical equilibria, recovery controls and replay invariants. No species expectations."""
from collections import Counter
from math import exp, isclose, log
from random import Random
from balance import capture_region, capture_point, dot, hull, load_ranges, signed_margin, span, weighted_sum
from balance_report import REPORT, ROOT, load, static, clipped
import json


def box(x,z,r):
    return hull((x+dx,z+dz) for dx in (-r,r) for dz in (-r,r))


def close(x,y):
    assert isclose(x,y,abs_tol=1e-8),(x,y)


def controls():
    origin=(0,0)
    assert signed_margin((),origin) is None
    close(signed_margin(box(0,0,1),origin),1)
    close(signed_margin(box(0,0,1),(4,5)),-5)
    assert load_ranges({"left":((-1,0),),"right":((1,0),)},(2,0)) is None
    loads=load_ranges({"a":((-1,0),),"b":((1,0),),"air":()},(.5,0))
    assert loads=={"a":(.25,.25),"b":(.75,.75),"air":(0.,0.)}
    triangle={"a":((0,0),),"b":((2,0),),"c":((0,2),)}
    for key,w in zip(triangle,(.5,.25,.25)):
        for v in load_ranges(triangle,(.5,.5))[key]:
            close(v,w)
    assert span(((-1,0),(1,0)),origin,(1,0))==(-1,1)
    assert span(((1,1),),origin,(1,0)) is None
    for h in (.5,1.,2.):
        result=static({"pad":box(.5,0,1)},origin,h,.08)
        for v,edge in zip(result["lateralVelocity"],(-.5,1.5)):
            close(capture_point(origin,(v,0),h,.08)[0],edge)

    # No foot under the initial center. A timely next contact can catch it, a late one cannot.
    first=box(1,0,.2)
    end=box(0,0,.5)
    for dt in (.1,log(2),2):
        region=capture_region([ (dt,first) ],end,1,1)
        close(min(p[0] for p in region),.8-1.3*exp(-dt))
    assert signed_margin(capture_region([(.1,first)],end,1,1),origin)>0
    assert signed_margin(capture_region([(2,first)],end,1,1),origin)<0
    assert not capture_region([(1,())],end,1,1)
    # An oblique cube cut at mid-height has extra support vertices on the cut edges.
    cube=[((i&1)+((i>>1)&1),(i>>1)&1,(i>>2)&1) for i in range(8)]
    assert max(p[0] for p in clipped(cube,.5))==1.5

    rng=Random(7)
    for _ in range(100):
        terms=[(rng.random(),hull((rng.uniform(-1,1),rng.uniform(-1,1))
                                 for _ in range(rng.randint(1,12)))) for _ in range(4)]
        result=weighted_sum(terms)
        for direction in [(rng.uniform(-1,1),rng.uniform(-1,1)) for _ in range(10)]:
            close(max(dot(p,direction) for p in result),
                  sum(w*max(dot(p,direction) for p in poly) for w,poly in terms))


def check_result(run):
    cases=run["cases"]
    reference=next(t for t in cases if t["condition"]=="intact")
    sham=next(t for t in cases if t["condition"]=="sham")
    assert reference["variants"]==sham["variants"]
    for case in cases:
        lost=set(case["lost"])
        for key,value in case["comparison"].items():
            assert (value=="unresolved_control")==(reference[key]!="inside")
        for t,base in zip(case["variants"],reference["variants"],strict=True):
            standing=t["standing"]
            if standing["margin"] is not None:
                assert standing["margin"]<=base["standing"]["margin"]+1e-8
            normal=standing["normal"]
            if normal:
                assert not lost.intersection(normal)
                assert sum(pair[0] for pair in normal.values())<=1+1e-8
                assert sum(pair[1] for pair in normal.values())>=1-1e-8
                for key,(low,high) in normal.items():
                    assert 0<=low<=high+1e-8 and high<=1+1e-8
                    margin=standing["afterLift"].get(key)
                    if margin is not None and abs(margin)>1e-8:
                        assert (low<1e-8)==(margin>0)
            if case["condition"]=="none":
                assert standing["margin"] is None and normal is None
                assert not case["jumps"] and t["hopping"]["status"]=="no_drive"
            if case["jumps"] and all(f["outcome"]=="landed" for f in case["jumps"]):
                assert all(f["peak"]>0 for f in case["jumps"])
                if standing["margin"] is not None:
                    close(t["hopping"]["margins"][0],standing["margin"])


if __name__=="__main__":
    controls()
    results=json.loads(REPORT.read_text(encoding="utf8"))
    runs=[r for m in results.values() for r in m["runs"].values()]
    assert len(runs)==len(load("travel",ROOT))
    for r in runs:
        check_result(r)
    print("OK",len(runs),"profiles",sum(len(r["cases"]) for r in runs),"comparisons",
          Counter(f["outcome"] for r in runs for c in r["cases"] for f in c["jumps"]))
