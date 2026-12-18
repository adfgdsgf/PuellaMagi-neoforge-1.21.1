"""Check experiment integrity without prescribing which creatures should retain a capability."""
from collections import Counter
import json
from dependency_report import REPORT, compare, route


def check_reasoning():
    def sample(status,sources,hits):
        return dict(probe=dict(status=status),sources=sources,values=dict(direct=hits,launch=0))

    a=sample("reference",["A"],1)
    b=sample("reference",[],0)
    alternate=sample("applied",["B"],2)
    quiet=sample("applied",[],0)
    unchanged=sample("unreached",["A"],1)
    assert compare(a,a,alternate,"direct")=="retained"
    assert route(a,a,alternate)=="alternative"
    assert route(a,b,alternate)=="unstable"
    assert compare(a,b,quiet,"direct")=="unstable"
    assert compare(a,a,quiet,"direct")=="missing"
    assert compare(b,b,quiet,"direct")=="absent"
    assert compare(a,a,unchanged,"direct")=="untested"
    assert route(a,a,unchanged)=="untested"


def check_applied(mode,t,base):
    p=t["probe"]
    assert p["initial"]==p["end"]
    if mode=="REMOVE_GOAL":
        assert base["sources"]==[p["goal"]]
        assert p["goal"] not in t["sources"]
    elif p["before"]!=p["initial"]:
        assert p["before"]["main"]!="minecraft:air"
        assert p["initial"]["main"]=="minecraft:air"
        assert p["initial"]["off"]==p["before"]["main" if mode=="TRANSFER" else "off"]
    else:
        assert p["interceptions"]>0
        event={"NO_SWING":"swing","NO_USE":"using","NO_JUMP":"jump"}.get(mode)
        if event:
            assert t["values"][event]==0


def verify(data):
    totals=Counter()
    layout=None
    for series in data.values():
        pairs=series["pairs"]
        assert pairs.keys()=={"FAR","NEAR"}
        shape={(start,row["pair"],mode) for start,rows in pairs.items()
               for row in rows for mode in row["trials"]}
        if layout is None:
            layout=shape
        assert shape==layout
        for start,rows in pairs.items():
            assert {r["pair"] for r in rows}==set(range(1,6))
            for row in rows:
                trials=row["trials"]
                base=trials["CONTROL"]
                assert base["state"]==trials["REPEAT"]["state"]
                for mode,t in trials.items():
                    p=t["probe"]
                    totals[p["status"]]+=1
                    assert t["unmatched"]==0
                    assert t["position"]["inReach"]==(start=="NEAR")
                    assert not t["position"]["overlapping"]
                    assert t["state"]["item"]==p["initial"]["main"]
                    if p["status"]=="applied":
                        check_applied(mode,t,base)
                    elif p["status"]=="reference":
                        assert mode in ("CONTROL","REPEAT") and not p["interceptions"]
                    else:
                        assert set(t["comparison"].values())=={"untested"}
                        assert t["route"]=="untested"
    assert totals["applied"] and totals["reference"]
    print(len(data),"series",sum(totals.values()),"rounds",dict(totals))


if __name__=="__main__":
    check_reasoning()
    verify(json.loads(REPORT.read_text(encoding="utf8"))["results"])
