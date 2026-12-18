"""Audit nomination budgets and report actual outcomes. Numerical scores do not measure visual appeal."""
import json
from collections import Counter
import numpy as np
from infer import EPSILON
from goal_trial import ROOT, BRANCHES, Experiment, SEGMENTS, tasks, load
from experience_trial import OUT, POLICIES, TRAINING, train
from motion_experience import MotionMemory
from motion_review import examples, VARIANTS, OUT as FILMS


def comparison(a,b):
    if all(x["loss"]-y["loss"]>EPSILON for x,y in zip(a,b,strict=True)):
        return "improved"
    if all(y["loss"]-x["loss"]>EPSILON for x,y in zip(a,b,strict=True)):
        return "worse"
    return "unclear"


def compare():
    data=[load(t[0],OUT) for t in tasks()]
    scores={}
    for env in ("familiar","novel","slippery"):
        pairs={m:Counter() for m in (*POLICIES[1:],"recallOverArchive","combinedOverCoverage")}
        for item in data:
            levels=item["levels"]
            for query in (*BRANCHES,"side"):
                rows=[r[env][query]["policies"] for r in levels]
                for row,r in zip(rows,levels,strict=True):
                    assert r["size"]==SEGMENTS*(1+len(BRANCHES))
                    assert len({len(v["ids"]) for v in row.values()})==1
                    for v in row.values():
                        assert v["winner"] in v["ids"] and np.isfinite(v["loss"])
                    for baseline,method in (("random","recall"),("random","archive"),("coverage","combined")):
                        assert row[baseline]["ids"][:-1]==row[method]["ids"][:-1]
                    for policy in ("random","coverage","archive"):
                        assert row[policy]["ids"]==r[env][BRANCHES[0]]["policies"][policy]["ids"]
                for test,counts in pairs.items():
                    policy,_,base=test.partition("Over")
                    metric=comparison([r[base.lower() or "random"] for r in rows],[r[policy] for r in rows])
                    counts[metric]+=1
        scores[env]=pairs
    return scores


def live():
    tally=Counter()
    scenes={}
    for task in examples():
        tag=task[0]
        results={m:load(tag+"-"+m,FILMS) for m in VARIANTS}
        assert len({json.dumps(v["frames"][0]) for v in results.values()})==1
        for mode,r in results.items():
            assert len(r["contacts"])+1==len(r["frames"])
            assert np.isfinite(r["frames"]).all()
            if mode=="recent":
                for i,c in enumerate(r["choices"]):
                    assert c["history"]==i
                    assert not c["selected"] or c["recalled"]
                    tally["windows"]+=1
                    tally["nominated"]+=c["recalled"]
                    tally["used"]+=c["selected"]
        scenes[tag]={m:{k:r[k] for k in ("shift","peak","speedError","minUp")} for m,r in results.items()}
    return dict(tally=tally,scenes=scenes)


def isolation():
    task=next(tasks())
    ex=Experiment(task,1)
    memory,fork=train(ex,load(task[0],TRAINING)["levels"][0])
    a=ex.a
    state=a.restore(fork)
    original=memory.sense(state)
    state.qpos[[0,2]]+=[8.,-3.]
    moved=memory.sense(state)
    assert np.allclose(moved.features,original.features,atol=1e-10,rtol=0)
    other=MotionMemory(ex.search,1)
    assert len(other.history)==0
    for ep in list(memory.history)[:2]:
        samples=[dict(center=ep.before.center+p@ep.before.rotation.T,step=v@ep.before.rotation.T)
                 for p,v in zip(ep.travel,ep.velocity,strict=True)]
        other.remember(ep.before,ep.program,samples)
        assert len(other.history)==1 and np.array_equal(other.history[0].program,ep.program)


if __name__=="__main__":
    isolation()
    audit=dict(frozen=compare(),playback=live())
    (ROOT/"experience-report.json").write_text(json.dumps(audit,allow_nan=False,indent=2),encoding="utf8")
    print("PASS",audit["playback"]["tally"])
    for env,pairs in audit["frozen"].items():
        print(env,pairs["recall"],pairs["coverage"])
