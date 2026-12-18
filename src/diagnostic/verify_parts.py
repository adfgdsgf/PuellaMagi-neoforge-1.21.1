"""Check paired hand evidence. Never prescribe attack outcomes per species."""
from collections import Counter
import json
from part_report import MODELS, OUTPUT, TRIALS, attachments, phase


def controls():
    ref={"LEFT":[0],"RIGHT":[0]}
    pose=dict(baseline=dict(items=ref),restored=dict(items=ref),shifts=[
        dict(source=1,applications=1,items={"LEFT":[1],"RIGHT":[0]}),
        dict(source=2,applications=1,items={"LEFT":[0],"RIGHT":[1]})])
    assert attachments([pose,pose])=={"LEFT":1,"RIGHT":2}
    assert not attachments([pose,dict(pose,restored=dict(items={}))])
    # One shared transform cannot isolate two arms.
    both=dict(pose,shifts=[dict(source=1,applications=1,items={"LEFT":[1],"RIGHT":[1]})])
    assert not attachments([both,both])
    # Already fired, wrong side, wrong weapon, then the matching use and shot.
    events=[{},dict(arm="LEFT",token=1),{},{},{},dict(kind="damage")]
    def launch(index,side,token):
        return dict(index=index,kind="launch",itemReads=[(side,token)],outcomes=[5])
    result=phase([launch(0,"LEFT",1),dict(index=1,kind="using"),
                  launch(2,"RIGHT",1),launch(3,"LEFT",2),launch(4,"LEFT",1)],events)
    assert result["beforeNewUse"]==result["confirmed"]==result["hits"]==1


def verify():
    report=json.loads(OUTPUT.read_text(encoding="utf8"))
    models=json.loads(MODELS.read_text(encoding="utf8"))
    assert report["results"].keys()==models.keys()
    totals=Counter()
    directions={"MAIN","OFF"}
    expected={"CONTROL","REPEAT"}|{mode+"_"+role for role in directions
                                    for mode in ("NO_SWING","NO_USE","DISARM")}
    for label,r in report["results"].items():
        model=models[label]
        assert len(model["poses"])==6
        for p in model["poses"]:
            assert p["baseline"]==p["restored"]
            assert {str(row["source"]) for row in p["shifts"]}==p["names"].keys()
            assert all(row["applications"] for row in p["shifts"])
            totals["shifts"]+=len(p["shifts"])
        assert attachments([dict(p,names={}) for p in model["poses"]])==r["bindings"]
        assert len(r["pairs"])==5
        for group in r["pairs"].values():
            assert group.keys()==expected
            for t in group.values():
                totals[t["status"]]+=1
                assert t["unmatched"]==0
                assert not t["usedSpare"] or (t["switched"] and not t["sameItem"])
                assert t["after"]["hits"]<=t["after"]["confirmed"]<=t["after"]["launches"]
        data=json.loads((TRIALS/(label+".json")).read_text(encoding="utf8"))
        assert data["batch"]==report["batch"]
        for row in data["rounds"]:
            mode=row["setting"]["mode"]
            probe=row["probe"]
            trace=row["trace"]
            history=trace["hands"]
            assert history["changes"][0]["index"]==0
            cut=history["boundary"]
            assert 0<=cut<=len(trace["events"])
            assert history["changes"][0]["grip"]["items"]==model["hands"]
            side=row["setting"].get("side")
            if mode=="DISARM" and probe["status"]=="applied":
                main=side==trace["state"]["hand"]
                lost,kept=("main","off") if main else ("off","main")
                assert probe["before"][lost]!="minecraft:air" and probe["initial"][lost]=="minecraft:air"
                assert probe["before"][kept]==probe["initial"][kept]
            elif mode!="DISARM":
                assert probe["before"]==probe["initial"]
            for i,event in enumerate(trace["events"]):
                if event["kind"]=="blocked":
                    assert i>=cut and event["arm"]==side and event["detail"]==mode
                if i>=cut and side and event.get("arm")==side:
                    assert not (mode=="NO_USE" and event["kind"]=="using")
                    assert not (mode=="NO_SWING" and event["kind"]=="swing")
            totals["rounds"]+=1
    print("OK",dict(totals))


if __name__=="__main__":
    controls()
    verify()
