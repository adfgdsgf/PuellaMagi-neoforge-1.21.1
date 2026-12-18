"""Frozen-experience comparison: same body state, same per-policy forecast budget."""
import json
import numpy as np
from motion_timing import Motion
from motion_goal import Request, Choice
from motion_exploration import Exploration
from motion_experience import MotionMemory
from goal_trial import Experiment, BRANCHES, WINDOW, SEGMENTS, digest, ordered, parallel
from goal_review import OUT as TRAINING, reconstruct, reorder, load, ROOT, check_program
from pose_dynamics import REFERENCE_FRICTION

OUT=ROOT/"experience-trials"
POLICIES=("random","coverage","archive","recall","combined")
TEST_SEED=2
CAPACITY=32


def train(ex,records):
    """Recover only executed programs, verify the captured observations, then discard the source."""
    ex.search.repertoire=reorder(ex)
    memory=MotionMemory(ex.search,CAPACITY)
    prefix,tails=reconstruct(ex.search.repertoire,records)
    a=ex.a
    def record(start,program,steps):
        d=a.restore(start)
        for i,row in enumerate(steps):
            before=memory.sense(d)
            segment=np.array(program[i*WINDOW:(i+1)*WINDOW])
            for frame,measured in zip(segment,row["samples"],strict=True):
                a.tick(d,frame)
                actual=Motion.read(a,d)
                if not (np.array_equal(actual.center,measured["center"]) and
                        np.array_equal(actual.step,measured["step"])):
                    raise ValueError("training observation mismatch")
            memory.remember(before,segment,row["samples"])
        return a.snapshot(d)
    fork=record(ex.initial,prefix,records["prefix"])
    for name in BRANCHES:
        record(fork,tails[name],records["branches"][name])
    return memory,fork


def requests(speed):
    return {key:Request(speed*np.array(v)) for key,v in
            zip((*BRANCHES,"side"),((0.,1.),(0.,-1.),(0.,0.),(1.,0.)),strict=True)}


def candidates(memory,state,seed,goals):
    explore=Exploration(memory.search,memory.sensor)
    now=memory.sense(state)
    base=explore.sample(now.command,seed)
    wide=explore.spread(now.command,seed)
    rng=np.random.default_rng([*seed,0])
    archived=memory.history[int(rng.integers(len(memory.history)))]
    arbitrary=explore.substitute(base,memory.adapt(now,archived))
    for name,goal in goals.items():
        old=memory.recall(now,goal)
        proposal=memory.adapt(now,old)
        methods=dict(random=base,coverage=wide,archive=arbitrary,
                     recall=explore.substitute(base,proposal),combined=explore.substitute(wide,proposal))
        assert len(set(map(len,methods.values())))==1
        index=next(i for i,e in enumerate(memory.history) if e is old)
        yield name,index,methods


def compare(ex,memory,snapshot,seed):
    a=ex.a
    goals=requests(ex.speed)
    state=a.restore(snapshot)
    # Freeze all nominations before the first physical forecast. Share identical calculations only.
    pool={}
    slates={}
    memories={}
    for name,index,methods in candidates(memory,state,seed,goals):
        memories[name]=index
        slates[name]={}
        for method,programs in methods.items():
            ids=[]
            for p in programs:
                k=digest(p)
                if k not in pool:
                    check_program(ex.search.repertoire,snapshot[1],p)
                    pool[k]=p
                ids.append(k)
            slates[name][method]=ids
    forecasts=ex.search.forecast(state,pool.values())
    outcomes=dict(zip(pool,forecasts.options,strict=True))
    actual={}
    results={}
    for name,goal in goals.items():
        scores={}
        for method,ids in slates[name].items():
            choice=Choice(forecasts.start,[outcomes[k] for k in ids])
            index=choice.select(goal)
            winner=ids[index]
            if winner not in actual:
                _,step=ex.execute(snapshot,choice,goal)
                observed=step["samples"]
                points=np.array([s["center"] for s in observed])
                velocities=np.array([s["step"] for s in observed])
                if not np.array_equal(velocities,choice.options[index].steps):
                    raise ValueError("execution velocity mismatch")
                actual[winner]=(points,velocities)
            centers,steps=actual[winner]
            error=goal.error(forecasts.start,centers,steps)
            scores[method]=dict(ids=ids,winner=winner,loss=float(np.sqrt(error)),
                                end=(centers[-1]-forecasts.start).tolist())
        results[name]=dict(policies=scores,episode=memories[name])
    return results


def level(task,n):
    ex=Experiment(task,n)
    memory,familiar=train(ex,load(task[0],TRAINING)["levels"][n-1])
    # An unseen input changes posture and momentum. Do not train on it.
    a=ex.a
    d=a.restore(familiar)
    start=memory.sense(d)
    program=Exploration(ex.search,memory.sensor).sample(familiar[1],[TEST_SEED,0])[-1]
    for frame in program:
        a.tick(d,frame)
    fresh=a.snapshot(d)
    change=float(np.linalg.norm(start.features-memory.sense(d).features))
    result=dict(size=len(memory.history),shift=change)
    for label,state,friction in (("familiar",familiar,REFERENCE_FRICTION),
                                 ("novel",fresh,REFERENCE_FRICTION),
                                 ("slippery",fresh,REFERENCE_FRICTION/2)):
        a.surface(friction)
        result[label]=compare(ex,memory,state,[TEST_SEED,SEGMENTS])
        assert len(memory.history)==result["size"]
    return result


def measure(task):
    levels=[level(task,n) for n in (1,2)]
    tag,item,condition,_=task
    (OUT/(tag+".json")).write_text(json.dumps(dict(kind=item[0],condition=condition,levels=levels),
                                          allow_nan=False),encoding="utf8")
    return tag,[v["shift"] for v in levels]


if __name__=="__main__":
    OUT.mkdir(exist_ok=True)
    parallel(measure,ordered())
