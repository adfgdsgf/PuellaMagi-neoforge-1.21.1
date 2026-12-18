"""Budget, isolation, rigid membership and replay checks for per-group motion."""
import numpy as np
from group_report import report, suites, EPSILON
from group_trial import assemble, inputs, FULL, OUT, disturbance
from motion_measure import MaterialPoints
from group_contact import matched
from intent_trial import parallel, ROOT, load
from motion_timing import Clock
from timing_material import location
from timing_walk import WALK
from timing_surface import SURFACE


def verify_path(clock,row):
    groups=row["groups"]
    assert groups==clock.space.groups
    assert len({k for group in groups for k in group})==sum(map(len,groups))
    shared=row["shared"]
    independent=row["independent"]
    assert shared["forecasts"]==independent["forecasts"]<=4*(clock.active-1)
    assert shared["contacts"][:row["slip"]+1]==independent["contacts"][:row["slip"]+1]
    changed=False
    opposed=False
    for mode in (shared,independent):
        phases=np.asarray(mode["phases"])
        assert phases.shape==(clock.space.period,len(groups))
        assert np.all(np.abs(phases)<=clock.limit)
        assert np.all(np.diff(phases+np.arange(clock.space.period)[:,None],axis=0)>=0)
        assert not phases[:row["slip"]+1].any() and not phases[clock.active-1:].any()
        if mode is shared:
            assert np.all(np.ptp(phases,axis=1)==0)
        for i,offsets in enumerate(phases):
            if not offsets.any():
                continue
            pose=clock.at(i,offsets)
            nominal=clock.at(i)
            expected=nominal.copy()
            active=[]
            for group,t in zip(clock.groups,offsets,strict=True):
                sample=Clock.at(clock,i,t)
                for ch in group:
                    expected[ch]=sample[ch]
                if any(np.linalg.norm(sample[ch]-nominal[ch])>EPSILON for ch in group):
                    active.append(t)
            assert np.array_equal(pose,expected)
            assert np.array_equal(pose[:7],clock.space.assembly.rest[:7])
            if mode is independent and active:
                changed|=bool(np.ptp(offsets)>EPSILON)
                opposed|=bool(min(active)<-EPSILON and max(active)>EPSILON)
    return changed,opposed


def physical_split(clock,initial,row):
    """Branch at an opposed decision. Measure actual solids in the moving root frame."""
    a=clock.space.assembly
    d=a.fork(initial)
    sample=MaterialPoints(a)
    drive=disturbance(clock)
    def relative(state):
        refreshed=a.sample(state)
        xyz,_=sample.points(refreshed)
        return (xyz-refreshed.xpos[1])@refreshed.xmat[1].reshape(3,3)
    for i,phases in enumerate(row["independent"]["phases"]):
        if i>=row["active"]-1:
            break
        split=min(phases)<-EPSILON and max(phases)>EPSILON
        if split:
            assert i>row["slip"]
            saved=a.snapshot(d)
            control=a.restore(saved)
            a.tick(control,clock.at(i))
            neutral=relative(control)
            a.model.qpos_spring[:]=saved[1]
        drive.tick(d,clock.at(i,phases),None)
        if split:
            displacement=np.linalg.norm(relative(d)-neutral,axis=2)
            changed=[phase for keys,phase in zip(row["groups"],phases,strict=True)
                     if np.max(displacement[[key in keys for key in sample.sources]])>EPSILON]
            if changed and min(changed)<-EPSILON and max(changed)>EPSILON:
                return True
    return False


def check(task):
    tag,item,route=task
    earlier=load(tag,WALK if route is None else location(SURFACE))
    short=load(tag,OUT)["levels"]
    configs=[assemble(task,n)[1:] for n in (1,2)]
    counts=[]
    for continuous in ([False,True] if route is None else [False]):
        rows=load(tag,FULL)["levels"] if continuous else short
        checks=[]
        for i,row in enumerate(rows):
            state,clock=configs[i]
            if continuous:
                clock.active=clock.space.period
            assert row["active"]==clock.active
            assert row["fixed"]["delta"]==earlier[i][0]["fixed"]["delta"]
            if continuous:
                end=short[i]["active"]-1
                for mode in ("shared","independent"):
                    assert row[mode]["phases"][:end]==short[i][mode]["phases"][:end]
                    assert row[mode]["contacts"][:end]==short[i][mode]["contacts"][:end]
            changed,opposed=verify_path(clock,row)
            actual=opposed and physical_split(clock,state,row)
            checks.append((changed,opposed,actual))
        counts.append(tuple(all(column) for column in zip(*checks)))
    return tag,counts


def verify():
    assert report()==load("group-report",ROOT)
    for _,folder,controls,tags in suites():
        for tag in tags:
            data=load(tag,folder)
            pairs=matched(data)
            if pairs:
                expected=[(i,k) for i,k in pairs if i>data["levels"][0]["slip"]+1]
                for tests in load(tag,controls):
                    assert [(x["tick"],x["group"]) for x in tests]==expected
                    for x in tests:
                        assert np.allclose(np.subtract(x["outgoing"],x["unsupported"]),x["delta"])
    parallel(check,list(inputs()))
    print("PASS: contact replay, equal budgets, nominal prefixes, clock bounds, group isolation")


if __name__=="__main__":
    verify()
