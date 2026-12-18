"""Independent integrity checks for the planning budget, chronology and counterfactuals."""
import numpy as np
from horizon_report import report
from horizon_replay import REPLAY, common, rms, sacrifices
from horizon_trial import MODES, WINDOW, ROOT, load, inputs, OUT, SHORT, FULL
from infer import EPSILON
from motion_timing import Clock


def check_decisions(level,mode):
    result=level[mode]
    phases=np.array(result["phases"])
    n=len(phases)
    end=level["active"]-1
    slip=level["slip"]
    assert np.all(np.abs(phases)<=Clock.limit)
    assert np.all(np.diff(phases+np.arange(n)[:,None],axis=0)>=0)
    assert not phases[:slip+1].any() and not phases[end:].any()
    assert result["contacts"][:slip+1]==level["one"]["contacts"][:slip+1]
    assert result["material"][:slip+1]==level["one"]["material"][:slip+1]
    budget=end
    last=slip
    for decision in result["decisions"]:
        i=decision["tick"]
        span=decision["steps"]
        assert last<i<end
        expected=1 if mode=="one" else min(WINDOW,(end if mode=="committed" else n)-i)
        assert span==expected
        immediate=decision["immediateErrors"]
        chosen=decision["chosenErrors"]
        assert len(chosen)==len(immediate)==span
        assert chosen[0]+1e-12>=immediate[0] and rms(chosen)<=rms(immediate)+1e-12
        assert np.array_equal(phases[i],decision["chosen"])
        assert abs(chosen[0]-result["material"][i])<1e-12
        assert not phases[last+1:i].any()
        if mode=="committed":
            assert not phases[i+1:i+span].any()
            assert np.allclose(chosen,result["material"][i:i+span],rtol=0,atol=1e-12)
            last=i+span-1
            budget+=3*span
        else:
            last=i
            budget+=4*span-1
    assert budget==result["forecasts"]
    assert not phases[last+1:].any()


def check_pairs(tag,row):
    ticks=common(row)
    replays=load(tag,REPLAY)
    for level,probes in zip(row["levels"],replays,strict=True):
        assert ticks==[p["tick"] for p in probes]
        selected=sacrifices(level)
        actual=level["rolling"]
        for probe in probes:
            i=probe["tick"]
            decision=selected[i]
            stop=i+decision["steps"]
            assert actual["material"][i:stop]==probe["observed"]
            assert probe["observed"][0]-probe["errors"][0]>EPSILON
            assert np.isclose(probe["advantage"],rms(probe["errors"])-rms(probe["observed"]))
            for c in probe["contacts"]:
                t,k=c["tick"],c["group"]
                assert i<t<stop
                assert all(k not in f["patches"] for f in actual["contacts"][i-1:t])
                assert actual["contacts"][t]["patches"][k]["load"]==c["load"]
                assert np.allclose(np.subtract(c["outgoing"],c["unsupported"]),c["delta"])


def verify():
    assert report()==load("horizon-report",ROOT)
    total=0
    for tag,_,route in inputs():
        data=load(tag,OUT)
        previous=load(tag,SHORT if route else FULL)
        assert data["horizon"]==WINDOW and len(data["levels"])==2
        for level,old in zip(data["levels"],previous["levels"],strict=True):
            for k in ("phases","contacts","material","delta","forecasts"):
                assert level["one"][k]==old["independent"][k]
            for mode in MODES:
                check_decisions(level,mode)
                total+=1
            assert level["one"]["forecasts"]==level["committed"]["forecasts"]
        check_pairs(tag,data)
    print("PASS",total,"sequences, previous choices unchanged, blind prefix, budgets, branch identities")


if __name__=="__main__":
    verify()
