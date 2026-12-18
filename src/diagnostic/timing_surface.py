"""Mid-action loss of traction on all floor contacts, independent of the earlier local screening."""
import json
from contact_trial import tasks, reviewed
from intent_paths import source, AXES, sequence
from intent_trial import ROOT, parallel
from timing_trial import baseline, examine

SURFACE=ROOT/"timing-surface"


def measure(task,directory=SURFACE,instrument=None):
    tag,route=task
    goal=sequence(AXES[route[1]],route[2])[0]
    levels=[]
    for refinement in (1,2):
        _,space,state,_=source(route[0],refinement)
        expected=reviewed(route,refinement)[0]
        sensor=instrument(space.assembly) if instrument else None
        _,clock,reference=baseline(space,state,expected,sensor)
        probe=dict(group="+".join(dict.fromkeys(space.assembly.sources.values())),tick=clock.active//2-1)
        levels.append([examine(space,state,expected["command"],goal,clock,reference,probe,sensor)])
    (directory/(tag+".json")).write_text(json.dumps(levels,allow_nan=False),encoding="utf8")
    return tag,[(x["fixed"]["final"],x["live"]["final"]) for [x] in levels]


def inputs():
    return [(tag,route) for tag,_,route in tasks() if route]


if __name__=="__main__":
    SURFACE.mkdir(exist_ok=True)
    parallel(measure,inputs())
