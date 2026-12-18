"""Same trials, same controller. Change only the measurement of motion."""
from functools import partial
from intent_trial import ROOT, parallel
from motion_measure import MaterialPoints
import timing_surface
import timing_trial


def location(run):
    return ROOT/(run.name+"-material")


if __name__=="__main__":
    for module,directory in ((timing_surface,timing_surface.SURFACE),(timing_trial,timing_trial.TIMING)):
        output=location(directory)
        output.mkdir(exist_ok=True)
        sample=partial(module.measure,directory=output,instrument=MaterialPoints)
        parallel(sample,list(module.inputs()))
