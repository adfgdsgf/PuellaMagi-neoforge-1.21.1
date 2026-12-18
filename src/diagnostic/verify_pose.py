"""Invariants for the free-body experiment, independent of entity and part names."""
from collections import Counter
import json
import numpy as np
from infer import PIXEL
from pose_dynamics import Assembly
from pose_geometry import Recording
from pose_review import RAW, motion, cases, load
from pose_report import REPORT


def cube(center,half):
    return [v+half*(1 if corner & (1<<i) else -1)
            for corner in range(8) for i,v in enumerate(center)]


def synthetic():
    # Both parts move as a single rigid object in renderer space. This is not a locomotor input.
    frames=[]
    for phase in ("idle","walk"):
        for tick in range(32):
            shift=(0 if phase=="idle" else tick/8)
            parts=[dict(id="a",coords=cube((0,.25,shift),.25)),
                   dict(id="b",coords=cube((0,.625,shift),.125))]
            frames.append(dict(tick=tick,input=phase,parts=parts))
    rec=Recording(frames)
    assembly=Assembly(rec,[],.08)
    assert not assembly.channels
    assert assembly.model.nu==0
    d,state=assembly.settle(0,.6)
    assert set(state["loads"])=={"a"}
    idle=assembly.play(d,"idle")
    walk=assembly.play(d,"walk")
    assert idle==walk and motion(dict(idle=idle,walk=walk))["direction"]==0
    assert np.linalg.norm(walk["end"])<1e-6
    lost=Assembly(rec,["a"],.08)
    d,state=lost.settle(0,.6)
    assert set(state["loads"])=={"b"} and abs(state["drop"][1]-.5)<.01
    assert lost.model.nv==6 and lost.model.nu==0
    # A rigid translation at an initial velocity survives on a frictionless floor.
    _,coast=lost.settle(.08,0)
    assert abs(coast["residualSpeed"]-.08)<1e-6


def verify():
    report=json.loads(REPORT.read_text(encoding="utf8"))
    controls=Counter()
    totals=Counter()
    for kind,label,i,groups,body in cases():
        result=report[kind][str(i)]
        raw=load(f"{label}-{i}",RAW)
        assert raw["kind"]==kind and raw["run"]==i
        if "error" in raw:
            assert result==dict(error=raw["error"])
            controls["unsupported"]+=1
            continue
        assert set(result["lost"])==groups.keys()
        assert {o["removed"]["entry"] for o in result["pairs"]}=={0,body["velocity"][0]}
        for t in raw["trials"]:
            omitted={p for key in t["removed"] for p in key.split("+")}
            for obs in t["observations"]:
                assert not omitted.intersection(obs["settled"]["loads"])
                for mode in ("idle","walk"):
                    if mode not in obs:
                        continue
                    trace=obs[mode]
                    assert len(trace["trace"])==128 and np.isfinite(trace["trace"]).all()
                    assert not omitted.intersection(trace["contacts"])
                    if not t["animated"]:
                        assert obs["walk"]==obs["idle"]
                    if obs["friction"]==0:
                        assert not trace["positive"] and not trace["negative"]
        for pair in result["pairs"]:
            base,removed=pair["intact"],pair["removed"]
            assert base["entry"]==removed["entry"]
            controls[(base["axis"],removed["axis"])]+=1
            totals[pair["status"]]+=1
            if "precision" in pair and pair["status"]!="inconclusive_precision":
                a,b=pair["precision"]
                assert 2*a["steps"]==b["steps"]
                assert a["dry"]["direction"]==b["dry"]["direction"]==removed["direction"]
            for row in pair.get("replay",[]):
                assert row["kind"]==kind and row["run"]==i
                assert row["speed"]==removed["entry"]
                if pair["status"] in ("positive_z","negative_z"):
                    assert set(row["axes"])=={"z-"}
                    assert row["active"]["direction"]==removed["direction"]
                    assert abs(row["neutral"]["net"][2])<PIXEL
                    assert all(t["metrics"]["direction"]==removed["direction"] for t in row["sensitivity"])
    print("PASS",dict(controls),dict(totals))


if __name__=="__main__":
    synthetic()
    verify()
