"""Independent controls for the extended fixture. No names here feed the inference or trace."""
from collections import Counter
from hashlib import sha256
from pathlib import Path
from action_report import FRAMES, ACTIONS, summarize
from report import load

# Track the original code independently of line endings in a checkout.
source=Path(__file__).with_name("infer.py").read_bytes().replace(b"\r\n",b"\n")
assert sha256(source).hexdigest()=="e7579861802863859076c9c8dd694f66e5db56caca2c516b796980991d5fe00b"


def check_join():
    # A shared tick and goal class do not imply a shared invocation. Impacts may arrive out of order.
    state=dict(hand="RIGHT",item="bow")
    model=dict(state=state,attachments={"test":[7]})
    def event(i,kind,**kw):
        return dict(time=1,kind=kind,invocation=dict(id=i,goal="test"),**kw)
    rows=[event(1,"read",hand="MAIN_HAND",detail="bow"),event(2,"launch",projectile=11),
          event(1,"launch",projectile=12),event(3,"damage",projectile=12),
          event(4,"impact",projectile=11,detail="target"),event(5,"damage",projectile=13)]
    report=summarize(model,dict(state=state,events=rows))
    a,b=report["actions"]
    assert "attachmentCandidates" not in a and b["attachmentCandidates"]=={"test":[7]}
    assert a["outcomes"]==[4] and b["outcomes"]==[3] and report["counts"]["unmatched"]==1
    try:
        summarize(model,dict(state=dict(state,hand="LEFT"),events=rows))
    except ValueError:
        return
    raise AssertionError("mismatched main arm accepted")


def label(model,part):
    return model["truth"][part].split("/")[-1].replace("_","").lower()


def check_models(data):
    biped={"husk","iron_golem","villager","chicken","pillager","vindicator"}
    quadruped={"cow","pig","wolf","cat","sheep"}
    for name,entry in data.items():
        assert len(entry["models"])==3
        for m in entry["models"]:
            assert m["supports"] is not None
            legs={label(m,i) for i in m["supports"]}
            if name in biped or name.startswith(("stray_","guard_")):
                assert legs=={"leftleg","rightleg"},name
            elif name in quadruped:
                assert legs=={side+end+"leg" for side in ("left","right") for end in ("front","hind")},name
            elif name in {"spider","cave_spider"}:
                assert legs=={side+mid+end+"leg" for side in ("left","right")
                              for mid in ("","middle") for end in ("front","hind")}
            else:
                assert not legs,name
            if name=="vindicator":
                changes=m["incomparable"]["attack"]
                assert len(changes)==32 and all(c["appeared"] and c["hidden"] for c in changes)
                assert m["attachments"]["idle"]==[0] and "attack" not in m["dominant"]
            else:
                assert not m["incomparable"],name
            ids={i for i in m["anchor"] if i>0}
            if m["state"]["item"]!="minecraft:air":
                assert len(ids)==1
                expected="leftarm" if name=="stray_left" else "rightarm"
                assert label(m,str(next(iter(ids)))+".1")==expected
                assert m["masks"]==[dict(binding=next(iter(ids)),visible=False)]
            else:
                assert not ids


def check_actions(data):
    totals=Counter()
    for name,entry in data.items():
        if not entry["trials"]:
            continue
        assert len(entry["trials"])==3
        raw=load(name,ACTIONS)
        for row,trial in zip(raw,entry["trials"],strict=True):
            counts=Counter(trial["counts"])
            totals.update(counts)
            assert not counts["unmatched"]
            assert all(e["stack"] for e in row["events"])
            if name=="rabbit":
                assert counts["jump"] and counts["move"]
            if name in {"spider","bee","guard_unarmed","stray_unarmed"}:
                assert counts["swing"] and counts["damage"] and not counts["launch"]
                assert not any(a.get("attachmentCandidates") for a in trial["actions"])
            if name in {"stray_left","stray_bow","guard_bow","guard_crossbow","pillager"}:
                shots=[a for a in trial["actions"] if a["kind"]=="launch"]
                assert shots and all(a["invocation"] and a.get("attachmentCandidates") for a in shots)
            if name in {"guard_sword","stray_sword","vindicator"}:
                assert counts["damage"] and not counts["launch"]
            if name=="snow_golem":
                assert counts["launch"] and not counts["damage"]
    assert sum(t["counts"].get("contactShots",0) for t in data["snow_golem"]["trials"])>0
    print("Observed events",dict(totals))


if __name__=="__main__":
    check_join()
    results=load("combined",FRAMES)
    assert len(results)==29 and sum(bool(r["trials"]) for r in results.values())==18, "full fixture requires Guard Villagers"
    check_models(results)
    check_actions(results)
    print("OK: pose controls, topology changes, hand reversal, independent invocations and projectile lifetimes")
