"""Summarize actual render captures. Labels are restored only after the name-blind inference step."""
import json
from pathlib import Path
from infer import analyze, center, near_floor, PIXEL

DIR=Path(__file__).resolve().parents[2]/"build"/"body-probe"/"evidence"


def load(label, folder=DIR):
    return json.loads((folder/(label+".json")).read_text(encoding="utf8"))


def comparable(inputs):
    """Compare whole poses only when the same geometry is observable in both states."""
    baseline=inputs["idle"]
    shape={p:len(v) for p,v in baseline[0].items()}
    accepted,changed={},{}
    for mode,seq in inputs.items():
        if len(seq)!=len(baseline):
            raise ValueError(f"incomplete sequence: {mode}")
        differences=[]
        for i,frame in enumerate(seq):
            sizes={p:len(v) for p,v in frame.items()}
            if sizes!=shape:
                differences.append(dict(tick=i,appeared=sorted(sizes.keys()-shape.keys()),
                        hidden=sorted(shape.keys()-sizes.keys()),
                        resized=sorted(p for p in sizes.keys() & shape.keys() if sizes[p]!=shape[p])))
        if differences:
            changed[mode]=differences
        else:
            accepted[mode]=seq
    return accepted,changed


def derive(server, folder=DIR):
    frames=load(server["scenario"],folder)
    truth={p["id"]: p["label"] for f in frames for p in f["parts"]}
    inputs={}
    equipment=set()
    masks=[]
    anchors={}
    for frame in frames:
        if frame["input"]=="masked":
            masks.append(dict(visible=any(p["source"]==frame["hand"] for p in frame["parts"]),
                        binding=frame["hand"]))
            continue
        equipment.add(frame["hand"])
        anchors.setdefault(frame["input"],set()).add(frame["hand"])
        sequence=inputs.setdefault(frame["input"],[])
        if frame["tick"]!=len(sequence):
            raise ValueError("unmatched frame index")
        sequence.append({p["id"]:p["coords"] for p in frame["parts"]})
    metadata=dict(**server,truth=truth,frames=len(frames),anchor=sorted(equipment),
                  attachments={m:sorted(ids) for m,ids in anchors.items()},masks=masks,
                  masked=masks[0] if len(masks)==1 else None,
                  unique=len({p["source"] for p in frames[0]["parts"]}))
    inputs,changed=comparable(inputs)
    if not {"idle","walk"}<=inputs.keys():
        return dict(**metadata,incomparable=changed,supports=None)
    ids=inputs["idle"][0]
    result=analyze(inputs)
    # Blind negative control: rekey and reverse every part, then require identical predictions.
    aliases={p:str(i+100) for i,p in enumerate(reversed(ids))}
    control=analyze({mode:[{aliases[p]:frame[p] for p in reversed(ids)} for frame in seq]
                     for mode,seq in inputs.items()})
    assert {aliases[p] for p in result["supports"]}==set(control["supports"])
    for k,parts in result["dominant"].items():
        assert {aliases[p] for p in parts}==set(control["dominant"][k])
        assert {tuple(sorted(aliases[p] for p in pair)) for pair in result["pairs"][k]}=={tuple(t) for t in control["pairs"][k]}
    probes={}
    for mode,seq in inputs.items():
        i=max(range(len(seq)),key=lambda i: sum((a-b)**2 for p in ids
              for a,b in zip(seq[i][p],inputs["idle"][0 if mode=="idle" else i][p])))
        probes[mode]={"frame":i,"support_trace":[[p for p in result["supports"] if near_floor(frame[p],PIXEL)] for frame in seq],"floor":[p for p,c in seq[i].items() if near_floor(c,PIXEL)],
                      "points":{p:[round(x,4) for x in center(c)] for p,c in seq[i].items()}}
    return dict(**metadata,**result,incomparable=changed,representative=probes)


if __name__=="__main__":
    results=[derive(s) for s in load("server")]
    for r in results:
        print(r["scenario"],"ground",r["supports"],"anchors",r["anchor"],"shared",r.get("collective"),
              "response",{k:parts for k,parts in r.get("dominant",{}).items() if parts and k not in ("idle","walk")})
    print("frames",sum(r["frames"] for r in results))
    (DIR/"results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf8")
