"""Compare free settling, idle motion and existing locomotor input from one initial state."""
from concurrent.futures import ProcessPoolExecutor
import json
import os
from gait_profiles import ROOT, load, profile
from pose_geometry import Recording
from pose_dynamics import REFERENCE_FRICTION, Assembly


MOTION=ROOT/"motion"
RAW=ROOT/"postures"


def releases(groups):
    yield "intact",()
    for key in groups:
        yield "single",(key,)
    yield "absent",tuple(groups)


def observe(assembly,speed,friction):
    d,settled=assembly.settle(speed,friction)
    idle=assembly.play(d,"idle")
    walk=assembly.play(d,"walk")
    return dict(speed=speed,friction=friction,settled=settled,idle=idle,walk=walk)


def run(item):
    kind,label,run,expected,body=item
    tag=f"{label}-{run}"
    result=dict(kind=kind,run=run,trials=[])
    try:
        frames=load(label,MOTION/f"run-{run}")
        measured=profile([f for f in frames if f["tick"]<32])
        if measured.get("drives")!=expected:
            raise ValueError("support trajectories differ from original capture")
        result["audit"]={p["id"]:p["label"] for p in frames[0]["parts"]}
        rec=Recording(frames)
        for condition,removed in releases(expected):
            if condition=="single" and run!=2:
                continue
            a=Assembly(rec,removed,body["gravity"])
            trials=[]
            if condition=="single":
                # Isolate passive settling after single support loss. No gait command.
                _,settled=a.settle(0,REFERENCE_FRICTION)
                trials.append(dict(settled=settled,speed=0,friction=REFERENCE_FRICTION))
            else:
                for speed in (0,body["velocity"][0]):
                    trials.append(observe(a,speed,REFERENCE_FRICTION))
                if condition=="absent":
                    trials.append(observe(a,0,0))
            result["trials"].append(dict(condition=condition,removed=removed,
                                          animated=a.animated,observations=trials))
    except (ValueError,RuntimeError) as error:
        result["error"]=str(error)
    (RAW/(tag+".json")).write_text(json.dumps(result,allow_nan=False),encoding="utf8")
    return tag,result.get("error","ok")


def cases():
    recordings={r["type"]:r["detail"] for r in load("catalog",MOTION) if r["result"]=="sampled"}
    measurements={(r["type"],r["run"]):r["trials"][0]["body"] for r in load("travel",ROOT)}
    for p in load("profiles",ROOT):
        kind,i=p["type"],p["run"]
        yield kind,recordings[kind],i,p["drives"],measurements[kind,i]


if __name__=="__main__":
    RAW.mkdir(parents=True,exist_ok=True)
    os.environ["OPENBLAS_NUM_THREADS"]="1"
    with ProcessPoolExecutor(max_workers=6) as workers:
        for tag,status in workers.map(run,cases()):
            print(tag,status,flush=True)
