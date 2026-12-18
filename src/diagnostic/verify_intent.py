"""Check experimental isolation, objective symmetry and continuous physical replay."""
from collections import Counter
import numpy as np
import mujoco as mj

from coordination import Coordinator
from intent_paths import AXES, RESULT, sequence, evaluate, source
from intent_trial import ROOT, key, subjects, load
from intent_report import summarize
from infer import PIXEL


def synthetic():
    # Arbitrary orientation and ordering. A response is a measured motion, not a command to move the root.
    def sample(x,z):
        return dict(delta=[x,0,z],minUp=1.,drift=0.)
    still=sample(0,0)
    options=[still,sample(.2,0),sample(0,.3),sample(-.4,0)]
    eye=np.eye(3)
    rotate=np.array([[0.,0.,1.],[0.,1.,0.],[-1.,0.,0.]])
    agent=Coordinator(eye,options)
    assert agent.choose(eye,(0,0))==0
    assert agent.choose(eye,(0,-1))==0
    assert agent.choose(eye,(1,0))==1
    assert agent.choose(rotate,(0,-1))==1
    assert agent.choose(rotate,(1,0))==2
    assert Coordinator(eye,options[:1]).choose(eye,(1,0))==0
    assert Coordinator(eye,[still,*options[:0:-1]]).choose(eye,(1,0))==3
    agent.observe(1,eye,sample(-.1,0))
    assert agent.choose(eye,(1,0))==0
    # Inertia, transverse sliding and overturning cannot qualify as steering.
    direction=sequence((0,1),1)
    def row(x,z):
        return dict(sample(x,z),grounded=1,up=[0.,0.,-1.])
    ok=[row(x*.3,z*.3) for x,z in direction]
    rest=[row(0,0) for _ in direction]
    assert evaluate(ok,direction,rest)["success"]
    assert not evaluate(ok,direction,ok)["success"]
    assert not evaluate([row(.5,z*.3) for x,z in direction],direction,rest)["success"]
    assert not evaluate([dict(r,minUp=-1.) for r in ok],direction,rest)["success"]


def check_program(space):
    # Inspect samples, not just endpoints. No translation, rotation or scripted velocity of the whole body.
    a=space.assembly
    assert a.model.nu==0
    for index,command in enumerate(space.commands):
        paired=space.synchronous[index]
        assert space.families[paired]!="coordinated"
        if space.families[index]!="coordinated":
            assert paired==index
        else:
            for k in space.groups[0]:
                channel=a.channels[k]
                assert np.array_equal(command[:,channel],space.commands[paired][:,channel])
        assert np.all(command[:,:7]==a.rest[:7])
        assert np.all(command[space.duration:]==a.rest)
        for channels,offsets,_ in space.clusters:
            for pose in command[:space.duration]:
                mat=np.empty(9)
                mj.mju_quat2Mat(mat,pose[channels[0]][3:])
                centers=[pose[ch][:3]+offset for ch,offset in zip(channels,offsets)]
                expected=(offsets-offsets[0])@mat.reshape(3,3).T
                assert np.allclose(centers-centers[0],expected,atol=1e-12,rtol=0)


def verify():
    report=load("intent-report",ROOT)
    counts=Counter()
    for sub in subjects():
        tag=key(sub)
        result=report[tag]
        assert result==summarize(sub)
        path=load(tag,RESULT)
        if path["status"]!="ready":
            assert not result["tests"]
            continue
        trained,space,initial,_=source(sub)
        check_program(space)
        assert len(trained["responses"])==len(space.commands)
        assert all(t["command"]==0 for t in path["rest"])
        for axis,rows in path["runs"].items():
            assert {r["sign"] for r in rows}=={-1,1}
            for trial in rows:
                goals=sequence(AXES[axis],trial["sign"])
                checked=evaluate(trial["records"],goals,path["rest"])
                assert all(trial[k]==value for k,value in checked.items())
                counts["sequences"]+=1
        for t in result["tests"]:
            if t.get("confirmed"):
                assert t["initial"] and t["minAdvantage"]>PIXEL and t["maxSmoothDrift"]<PIXEL
                assert not t["blind"]
                assert t["matched"]["changed"] or t["matched"]["either"]
                counts["confirmed"]+=1
    print("OK",dict(counts))


if __name__=="__main__":
    synthetic()
    verify()
