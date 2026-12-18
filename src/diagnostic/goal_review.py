"""Change the ordering, preserve the movement envelope and replay frozen joint commands."""
import json
import numpy as np
from motion_repertoire import arc, Repertoire
from motion_timing import Motion
from infer import EPSILON
from pose_dynamics import REFERENCE_FRICTION
from goal_trial import (ROOT, OUT, Experiment, BRANCHES, SEGMENTS, WINDOW, DRAWS, SEED,
                        ordered, load, parallel, digest)
from goal_report import summary

REVIEW=ROOT/"goal-review"


def reorder(experiment):
    a=experiment.a
    # Permute the two clips and reverse individual trajectories independently. Keep all
    # intra-clip motion magnitudes; destroy the original clock and inter-group phasing.
    old=experiment.repertoire
    for j,part in enumerate(old.ranges):
        clips=a.targets[:,part.columns].reshape(2,a.steps,-1,7)
        clips=clips[::-1]
        clips[(j%2)]=clips[(j%2),::-1].copy()
        a.targets[:,part.columns]=clips.reshape(2*a.steps,-1,7)
    revised=Repertoire(a,experiment.recording)
    for left,right in zip(old.ranges,revised.ranges,strict=True):
        assert left.rotation==right.rotation and left.translation==right.translation
        assert np.array_equal(left.poses,right.poses)
    # A runtime read of original animation data would now fail.
    a.targets=None
    return revised


def check_program(repertoire,start,program):
    assert np.array_equal(program[:,:7],np.tile(start[:7],(len(program),1)))
    seq=np.concatenate((start[None,:],program))
    for joint in repertoire.ranges:
        samples=seq[:,joint.columns]
        centers=np.einsum("k,nkj->nj",joint.weights,samples[:,:,:3])
        shifts=np.linalg.norm(np.diff(centers,axis=0),axis=1)
        angles=arc(samples[1:,0,3:],samples[:-1,0,3:])
        assert np.max(shifts)<=joint.translation+EPSILON
        assert np.max(angles)<=joint.rotation+EPSILON
    for links,offsets,_ in repertoire.geometry.clusters:
        centers=np.stack([program[:,ch][:,:3]+offset for ch,offset in zip(links,offsets)],axis=1)
        assert np.allclose(np.linalg.norm(centers-centers[:,:1],axis=2),
                           np.linalg.norm(offsets-offsets[0],axis=1),atol=EPSILON,rtol=0)


def reconstruct(repertoire,record):
    def sequence(start,steps,first,passive=False):
        selected=[]
        for i,row in enumerate(steps,first):
            proposals=repertoire.propose(start,WINDOW,DRAWS,np.random.default_rng([SEED,i]))
            options=[next(proposals)] if passive and i>first else list(proposals)
            assert digest(options)==row["forecast"]
            program=options[row["index"]]
            assert digest(program)==row["hash"]
            check_program(repertoire,start,program)
            selected.extend(program)
            start=program[-1]
        return selected
    prefix=sequence(repertoire.rest,record["prefix"],0)
    tails={k:sequence(prefix[-1],record["branches"][k],SEGMENTS) for k in BRANCHES}
    tails["passive"]=sequence(prefix[-1],record["passive"],SEGMENTS,True)
    return prefix,tails


def replay(experiment,record):
    a=experiment.a
    prefix,tails=reconstruct(reorder(experiment),record)
    state=a.restore(experiment.initial)
    for target in prefix:
        a.tick(state,target)
    fork=a.snapshot(state)
    origin=Motion.read(a,state).center
    assert np.array_equal(origin,record["prefix"][-1]["samples"][-1]["center"])

    def run(program):
        state=a.restore(fork)
        centers=[]
        for target in program:
            a.tick(state,target)
            centers.append(Motion.read(a,state).center)
        if not np.all(np.isfinite(centers)) or np.any(state.warning.number):
            raise ValueError("unstable replay")
        return np.array(centers)

    for name,program in tails.items():
        rows=record["branches"][name] if name in BRANCHES else record[name]
        assert np.array_equal(run(program),[x["center"] for r in rows for x in r["samples"]])
    # Exact same initial linear and angular momentum in all four cases.
    a.surface(0.)
    try:
        passive=run(tails["passive"])
        return {name:float(np.max(np.linalg.norm((run(tails[name])-passive)[:,::2],axis=1)))
                for name in BRANCHES}
    finally:
        a.surface(REFERENCE_FRICTION)


def measure(task):
    tag=task[0]
    data=load(tag,OUT)
    flags=summary(data)["flags"]
    followup=any(flags[k] for k in ("both","reverse","braking"))
    controls=[]
    repeat=[]
    for refine,record in enumerate(data["levels"],1):
        experiment=Experiment(task,refine)
        if followup:
            repeat.append(experiment.run(seed=SEED+1))
        controls.append(replay(experiment,record))
    result=dict(smooth=controls)
    if followup:
        result["repeat"]=summary(dict(data,levels=repeat))
    (REVIEW/(tag+".json")).write_text(json.dumps(result,allow_nan=False),encoding="utf8")
    return tag,max(max(v.values()) for v in controls)


if __name__=="__main__":
    REVIEW.mkdir(exist_ok=True)
    parallel(measure,ordered())
