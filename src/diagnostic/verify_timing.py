"""Isolation and consistency checks for causal feedback. No desired success rates."""
import numpy as np
from intent_trial import ROOT, load
from intent_paths import source
from contact_feedback import inputs
from timing_report import suites, pairs, report
from timing_trial import baseline, Playback
from contact_trial import reviewed
from timing_material import location
from motion_measure import MaterialPoints
from motion_timing import Retiming, Clock
from pose_dynamics import TICK
from pose_intervention import orientation


def check_dynamics(route):
    _,space,state,_=source(route[0])
    a=space.assembly
    expected=reviewed(route,1)[0]
    sensor=MaterialPoints(a)
    after,clock,nominal=baseline(space,state,expected,sensor)
    # A complete undisturbed pass must be identical with the controller running.
    tracker=Retiming(clock,nominal,sensor)
    run=Playback(clock,a.tick,tracker)
    final,_=space.play(state,expected["command"],tick=run.tick)
    assert not any(run.decisions)
    assert all(np.array_equal(x,y) for x,y in zip(a.snapshot(after),a.snapshot(final)))
    d=a.fork(state)
    for i in range(clock.active):
        saved=a.snapshot(d)
        # Force off-reference forecasting, verify that no trial branch touches the live state.
        tracker.choose((i+1)%clock.active,d)
        assert all(np.array_equal(x,y) for x,y in zip(saved,a.snapshot(d)))
        for offset in [-Clock.limit,0.,Clock.limit] if clock.movable(i) else [0.]:
            target=clock.at(i,offset)
            assert np.array_equal(target[:7],a.rest[:7])
            for channels,offsets,_ in space.clusters:
                centers=[target[ch][:3]+pos for ch,pos in zip(channels,offsets)]
                assert np.allclose(np.linalg.norm(centers-centers[0],axis=1),
                                   np.linalg.norm(offsets-offsets[0],axis=1),atol=1e-12,rtol=0)
        a.tick(d,clock.at(i))
        sample=a.sample(d)
        p,v=sensor.points(sample)
        assert np.allclose(sensor.weights@p.sum(axis=1),sample.subtree_com[1],rtol=0,atol=1e-10)
        assert np.allclose(sensor.weights@v.sum(axis=1),sample.subtree_linvel[1]*TICK,rtol=0,atol=1e-10)


def verify():
    assert report()==load("timing-report",ROOT)
    eligible={tag:{(x["group"],x["tick"]) for x in probes} for tag,_,probes in inputs()}
    for group,metric,folder,tags in suites():
        observed={tag:set() for tag in tags}
        for tag,pair in pairs(folder,tags):
            observed[tag].add((pair[0]["group"],pair[0]["tick"]))
            for t in pair:
                i=t["offset"]
                offsets=np.array(t["decisions"])
                assert np.all(np.abs(offsets)<=Clock.limit)
                assert np.all(np.diff(np.arange(len(offsets))+offsets)>=0)
                assert not offsets[:i+1].any() and not offsets[t["active"]-1:].any()
                assert t["fixed"]["errors"][:i+1]==t["live"]["errors"][:i+1]
                assert all(x==0 for x in t["fixed"]["errors"][:i])
                if not offsets.any():
                    assert t["live"]==t["fixed"] and t["clean"] is None
                else:
                    assert all(x==0 for x in t["clean"]["errors"][:i+1])
                if group=="upright":
                    assert orientation(t["startUp"])=="y+"
        if group=="local":
            assert observed==eligible
        if metric=="center":
            for tag in tags:
                for coarse,fine in zip(load(tag,folder),load(tag,location(folder)),strict=True):
                    for a,b in zip(coarse,fine,strict=True):
                        assert a["fixed"]==b["fixed"] and a["command"]==b["command"]
    for _,route,_ in inputs():
        check_dynamics(route)
    print("PASS: same disturbances, causal decisions, rigid geometry, mass and velocity, undisturbed replay")


if __name__=="__main__":
    verify()
