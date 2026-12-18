"""Replay the chosen actions exactly, then change only relative phase, without reselection."""
from pose_dynamics import REFERENCE_FRICTION
import json
import numpy as np
from intent_generalization import requests
from intent_blind import BLIND, validated
from intent_paths import AXES, sequence, evaluate, source
from intent_trial import key, subjects, load, parallel, ROOT
from coordination import follow

REPLAY=ROOT/"intent-replay"


def compare(subject):
    tag=key(subject)
    checks=validated(tag)
    blind=load(tag,BLIND)
    evidence=[]
    for refine in (1,2):
        train,space,state,_=source(subject,refine)
        library=train["responses"]
        cached={}
        def replay(commands,friction):
            space.assembly.surface(friction)
            return follow(space,state,library,[(0,0)]*len(commands),forced=commands)
        def stationary(n,friction):
            if (n,friction) not in cached:
                cached[n,friction]=replay([0]*n,friction)
            return cached[n,friction]
        for axis,sign,level,records in checks:
            if refine!=level or any(t["success"] for t in blind if t["axis"]==axis and t["sign"]==sign):
                continue
            goals=requests(sign) if axis=="turn" else sequence(AXES[axis],sign)
            original=[r["command"] for r in records]
            aligned=[space.synchronous[i] for i in original]
            rest=stationary(len(records),REFERENCE_FRICTION)
            paired=replay(aligned,REFERENCE_FRICTION)
            comparison=evaluate(paired,goals,rest)
            if aligned==original and records!=paired:
                raise ValueError("matched replay diverged")
            # The linear calibration already has a matched frictionless control.
            drift=None
            if axis=="turn":
                free=replay(original,0)
                reference=stationary(len(records),0)
                deltas=np.cumsum([np.subtract(r["delta"],s["delta"])[[0,2]]
                                  for r,s in zip(free,reference,strict=True)],axis=0)
                drift=float(max(np.linalg.norm(deltas,axis=1)))
            evidence.append(dict(axis=axis,sign=sign,refine=refine,changed=aligned!=original,
                                 phaseControl=comparison,freeDrift=drift))
    (REPLAY/(tag+".json")).write_text(json.dumps(evidence,allow_nan=False),encoding="utf8")
    return tag,len(evidence)


if __name__=="__main__":
    REPLAY.mkdir(exist_ok=True)
    parallel(compare,[s for s in subjects() if validated(key(s))])
