"""One clock per measured motion group; one whole-body decision budget."""
import numpy as np
from motion_timing import Clock, Retiming


class GroupClock(Clock):
    def __init__(self,space,index):
        super().__init__(space,index)
        self.groups=[tuple(space.assembly.channels[k] for k in group) for group in space.groups]

    def phases(self,offset):
        if np.isscalar(offset):
            return (float(offset),)*len(self.groups)
        if len(offset)!=len(self.groups):
            raise ValueError("expected one offset per moving group")
        return tuple(offset)

    def at(self,i,offset=0.):
        phases=self.phases(offset)
        original=super().at(i)
        if not any(phases):
            return original
        if not self.movable(i):
            raise ValueError("locked boundary")
        result=original.copy()
        # Unrelated animation stays at nominal time. All parts of one attachment sample together.
        samples={}
        for group,phase in zip(self.groups,phases,strict=True):
            if phase:
                if phase not in samples:
                    samples[phase]=super().at(i,phase)
                for channel in group:
                    result[channel]=samples[phase][channel]
        return result


def interpolate_error(base,extremes):
    """Select a fractional phase from the response on both sides of the current frame."""
    candidates=[]
    for sign,tip in extremes.items():
        slope=tip-base
        norm=float(slope@slope)
        if not norm:
            continue
        weight=-float(slope@base)/norm
        # Endpoints were already measured. Bisect an interval with no interior minimum.
        if not 0.<weight<1.:
            weight=.5
        estimate=base+weight*slope
        candidates.append((float(estimate@estimate),sign*weight))
    return min(candidates,key=lambda item:item[0])[1] if candidates else 0.


class GroupTiming(Retiming):
    def __init__(self,clock,reference,sensor,independent):
        super().__init__(clock,reference,sensor)
        self.parts=[sensor.indices(g) for g in clock.space.groups] if independent else [slice(None)]

    def select(self,regular,residual):
        # Three common forecasts and one proposal for both policies. No per-link lookahead.
        tips={t:residual(t) for t in (-self.clock.limit,self.clock.limit)}
        phases=tuple(interpolate_error(regular[indices],{t:v[indices] for t,v in tips.items()})
                     for indices in self.parts)
        trial=phases[0] if len(phases)==1 else phases
        errors={0.:regular,**tips}
        # Coupling between groups is resolved in the full physical assembly.
        errors[trial]=residual(trial)
        return self.rank(errors,residual)

    def rank(self,errors,forecast):
        return min(errors,key=lambda t:float(errors[t]@errors[t]))
