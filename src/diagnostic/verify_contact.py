"""Check contact isolation, synthetic edge cases and consistency with the previous continuous traces."""
from collections import Counter
from math import hypot
from contact_events import probes, returns, transitions
from contact_trial import tasks, load, OUT, ROOT
from contact_report import report, stats
from contact_feedback import inputs, FEEDBACK
from intent_support import SUPPORT
from intent_trial import key
from pose_dynamics import REFERENCE_FRICTION


def synthetic():
    def row(**weights):
        return dict(unloaded=0,patches={k:dict(load=w,center=[0.,0.]) for k,w in weights.items()})
    first=row(a=2,b=2,c=1)
    last=row(a=2,b=2,c=1)
    last["patches"]["a"]["center"][0]=1.
    other=row(b=3,c=3)
    # A shared platform stays grounded. No majority, no prescribed order.
    assert not list(transitions([first,other,last]))
    assert probes([first,other,last])==[("a",0,2)]
    assert not probes([first,other,first])
    assert not list(returns([first,last]))
    assert not list(returns([first,dict(other,unloaded=1),last]))
    assert not list(returns([first,other]))
    assert not list(transitions([row(a=1),dict(other,unloaded=1),row(b=1)]))


def verify():
    synthetic()
    results=report()
    assert results==load("contact-report",ROOT)
    for tag,_,route in tasks():
        for refine,r in enumerate(load(tag,OUT)["levels"],1):
            frames=r["frames"]
            assert r["returns"]==list(returns(frames))
            assert r["changes"]==list(transitions(frames))
            for f in frames:
                assert 0<=f["unloaded"]<=r["steps"]
                assert bool(f["patches"])==(f["unloaded"]<r["steps"])
                for p in f["patches"].values():
                    assert p["load"]>0
                    assert hypot(*p["push"]) <= (REFERENCE_FRICTION+1e-12)*p["load"]
            for group,tests in r["tests"].items():
                for index,t in tests.items():
                    assert int(index)==t["tick"] and group==t["group"]
                    contact=t["free"]["patches"].get(group)
                    assert not contact or not any(contact["push"])
            if route:
                subject,axis,sign=route
                ref,=[v for v in load(key(subject),SUPPORT)
                      if (v["axis"],v["sign"],v["refine"])==(axis,sign,refine)]
                assert ref["samples"]==len(frames)*r["steps"]
                assert ref["unloaded"]==sum(f["unloaded"] for f in frames)

    counts=Counter()
    for tag,route,selected in inputs():
        levels=load(tag,FEEDBACK)
        assert len(levels)==2
        allowed={(p["group"],p["tick"]) for p in selected}
        visited=set()
        for pair in zip(*levels,strict=True):
            identity={(p["group"],p["tick"]) for p in pair}
            assert len(identity)==1 and identity<=allowed and not visited&identity
            visited.update(identity)
            counts["tested"]+=1
            for p in pair:
                assert bool(p["replay"])==(p["original"]!=p["changed"])
            if all(p["replay"] for p in pair):
                counts["switched"]+=1
                counts["lowerCost"]+=all(p["replay"]["switch"]["cost"]<p["replay"]["keep"]["cost"]
                                         for p in pair)
                counts["estimateOnly"]+=all(p["estimateOnly"]==p["changed"] and p["poseOnly"]==p["original"]
                                            for p in pair)
    print("PASS",len(results),"traces",stats(results.values()),dict(counts))


if __name__=="__main__":
    verify()
