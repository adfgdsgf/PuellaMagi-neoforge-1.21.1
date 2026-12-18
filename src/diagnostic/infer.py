"""Read-only motion evidence. Inputs are anonymous corner trajectories, never renderer, bone or species names."""
from math import sqrt
from statistics import fmean

# Model coordinates use 16 pixels per block. Tolerance is tested over half, one and two pixels.
PIXEL = 1 / 16
EPSILON = 1e-5


def center(vertices):
    return tuple(fmean(vertices[axis::3]) for axis in range(3))


def near_floor(vertices, tolerance):
    return abs(min(vertices[1::3])) <= tolerance


def distance(a, b):
    if len(a) != len(b):
        raise ValueError("geometry changed between matched samples")
    return sqrt(3 * fmean((x-y)**2 for x, y in zip(a, b)))


def correlation(a, b):
    x = [i - fmean(a) for i in a]
    y = [i - fmean(b) for i in b]
    scale = sqrt(sum(i*i for i in x) * sum(j*j for j in y))
    return sum(i*j for i, j in zip(x, y))/scale if scale > EPSILON**2 else 0


def gait(idle, walk, changes, tolerance):
    # First find geometry close to the actual model floor at rest. A low tail or a decorative
    # shell is not sufficient evidence. Require matched stride motion with an opposing phase.
    waves = {}
    for part, delta in changes.items():
        if delta <= EPSILON or not any(near_floor(f[part], tolerance) for f in idle):
            continue
        waves[part] = [center(w[part])[2]-center(i[part])[2] for i,w in zip(idle,walk)]
    return {p: min(correlation(a,b) for b in waves.values()) for p,a in waves.items()
            if any(correlation(a,b)<-0.5 for b in waves.values())}


def collective(frames, baseline):
    # Fit one axis-wise affine transform to the entire frame. If sufficient, a shared
    # squash cannot be treated as independent motion of many limbs.
    a = [v for p in baseline.values() for v in p]
    max_residual = 0
    changed = False
    for frame in frames:
        b = [v for p in baseline for v in frame[p]]
        for axis in range(3):
            u,v = a[axis::3],b[axis::3]
            x,y = fmean(u),fmean(v)
            den = sum((i-x)**2 for i in u)
            if den < EPSILON**2:
                return False
            k = sum((i-x)*(j-y) for i,j in zip(u,v))/den
            changed |= abs(k-1)>EPSILON
            max_residual = max(max_residual,max(abs(k*(i-x)+y-j) for i,j in zip(u,v)))
    return changed and max_residual < EPSILON


def mirror_pairs(frames, candidates):
    # A bilateral response must persist over a full cycle, not just one symmetric pose.
    pairs=[]
    for i,left in enumerate(candidates):
        for right in candidates[i+1:]:
            error, extent = 0,0
            for frame in frames:
                x,y,z = center(frame[left])
                u,v,w = center(frame[right])
                error = max(error, abs(x+u),abs(y-v),abs(z-w))
                extent = max(extent,abs(x-u))
            if extent > 2*PIXEL and error < PIXEL:
                pairs.append(sorted([left,right]))
    return sorted(pairs)


def analyze(samples):
    idle = samples["idle"]
    ids = list(idle[0])
    if not all(len(seq)==len(idle) and all(frame.keys()==idle[0].keys() for frame in seq)
               for seq in samples.values()):
        raise ValueError("unmatched animation samples")
    changes, prominent = {}, {}
    for mode, frames in samples.items():
        ref = idle if mode != "idle" else [idle[0]]*len(frames)
        delta = {part: sqrt(fmean(distance(a[part],b[part])**2 for a,b in zip(ref,frames))) for part in ids}
        changes[mode]=delta
        # A relative ranking of displaced geometry, not a confidence or action gate.
        rms = sqrt(fmean(n*n for n in delta.values()))
        prominent[mode]=[p for p in ids if delta[p]>max(rms,EPSILON)]
    legs = gait(idle,samples["walk"],changes["walk"],PIXEL)
    sweep = [sorted(gait(idle,samples["walk"],changes["walk"],eps)) for eps in (PIXEL/2,PIXEL,PIXEL*2)]
    supports = {p:round(c,4) for p,c in legs.items() if all(p in group for group in sweep)}
    pairs = {mode:mirror_pairs(samples[mode],parts) for mode,parts in prominent.items()}
    return dict(supports=supports, sensitivity=sweep, dominant=prominent, changes=changes, pairs=pairs,
                collective=[k for k,frames in samples.items() if collective(frames,idle[0])],
                near=[p for p,v in idle[0].items() if near_floor(v,PIXEL)])
