"""Measure transfers after the fact. This module has no connection to the motion policy."""
from math import dist
from infer import PIXEL


def dominant(frame):
    patches=frame["patches"]
    load=sum(p["load"] for p in patches.values())
    return next((k for k,p in patches.items() if 2*p["load"]>load),None)


def transitions(frames):
    # Never bridge an airborne interval. A loaded tie can lie between different majorities.
    previous=None
    for tick,row in enumerate(frames):
        if row["unloaded"]:
            previous=None
            continue
        key=dominant(row)
        if key is None:
            continue
        if previous and previous[1]!=key:
            yield dict(start=previous[0],before=previous[1],end=tick,after=key)
        previous=(tick,key)


def returns(frames):
    # No requirement that a single group holds most of the weight, or that feet take turns.
    last={}
    for i,frame in enumerate(frames):
        if frame["unloaded"]:
            last.clear()
            continue
        for key,patch in frame["patches"].items():
            start=last.get(key)
            if start is not None and i-start>1:
                prior=frames[start]["patches"][key]
                yield dict(group=key,start=start,end=i,distance=dist(prior["center"],patch["center"]))
            last[key]=i


def probes(frames):
    # Test every resolved relocation, not just those with large tangential forces.
    return [(e["group"],e["start"],e["end"]) for e in returns(frames) if e["distance"]>PIXEL]


def analyze(trace,selection):
    frames=trace.frames
    tests={}
    for key,start,end in selection:
        branch=tests.setdefault(key,{})
        for index in (start,(start+end)//2,end):
            if index not in branch:
                branch[index]=trace.branch(index,key)
    return dict(steps=trace.a.substeps,frames=frames,changes=list(transitions(frames)),
                returns=list(returns(frames)),tests=tests)
