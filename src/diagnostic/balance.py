"""Flat-ground normal reactions and capture regions, independent of game and anatomy."""
from math import atan2, exp, fsum, hypot, inf, sqrt, tau

# Round-off only. Contact tolerances are chosen by the measurement layer.
EPS = 1e-10


def dot(a, b):
    return a[0]*b[0]+a[1]*b[1]


def minus(a, b):
    return a[0]-b[0], a[1]-b[1]


def hull(points):
    points=sorted(set(points))
    if len(points)<3:
        return tuple(points)

    def half(seq):
        chain=[]
        for p in seq:
            while len(chain)>=2:
                x,y=minus(chain[-1],chain[-2])
                u,v=minus(p,chain[-1])
                if x*v-y*u>0:
                    break
                chain.pop()
            chain.append(p)
        return chain[:-1]
    return tuple(half(points)+half(reversed(points)))


def edges(poly):
    for i,p in enumerate(poly):
        yield p,minus(poly[(i+1)%len(poly)],p)


def normals(poly):
    # Include the endpoints of degenerate segments as bounds as well.
    if len(poly)<3:
        yield from ((1,0),(-1,0),(0,1),(0,-1))
    for _,(x,y) in edges(poly):
        length=hypot(x,y)
        if length:
            yield y/length,-x/length


def signed_margin(poly, point):
    """Positive inside, negative outside, None when no compression-only support exists."""
    if not poly:
        return None
    if len(poly)==1:
        return -hypot(*minus(point,poly[0]))
    inside=len(poly)>2
    distance=inf
    for a,v in edges(poly):
        w=minus(point,a)
        inside &= v[0]*w[1]-v[1]*w[0]>=0
        t=min(1,max(0,dot(w,v)/dot(v,v)))
        distance=min(distance,hypot(w[0]-v[0]*t,w[1]-v[1]*t))
    return distance if inside else -distance


def span(poly, point, direction):
    """Interval of t with point+t*direction in the convex support region."""
    if not poly:
        return None
    low,high=-inf,inf
    for n in normals(poly):
        slack=max(dot(p,n) for p in poly)-dot(point,n)
        slope=dot(direction,n)
        if abs(slope)<=EPS:
            if slack < -EPS:
                return None
        elif slope>0:
            high=min(high,slack/slope)
        else:
            low=max(low,slack/slope)
    return (low,high) if low<=high+EPS else None


def load_ranges(patches, point):
    """Possible normal-load fractions, not an arbitrary equal split.

    alpha on patch P is feasible iff point lies in alpha*P + (1-alpha)*others.
    A support-function inequality on every edge normal bounds alpha. All ranges
    describe the same equilibrium, so their maxima cannot be used independently.
    """
    active={k:v for k,v in patches.items() if v}
    margin=signed_margin(hull(p for poly in active.values() for p in poly),point)
    if margin is None or margin < -EPS:
        return None
    limits={}
    for key,poly in patches.items():
        if not poly:
            limits[key]=(0.,0.)
            continue
        other=hull(p for k,v in active.items() if k!=key for p in v)
        if not other:
            limits[key]=(1.,1.)
            continue
        lo,hi=0.,1.
        for n in (*normals(poly),*normals(other)):
            b=max(dot(p,n) for p in other)
            slope=max(dot(p,n) for p in poly)-b
            offset=dot(point,n)-b
            if slope>EPS:
                lo=max(lo,offset/slope)
            elif slope < -EPS:
                hi=min(hi,offset/slope)
            elif offset>EPS:
                return None
        if lo>hi+EPS:
            return None
        limits[key]=(min(lo,1.),max(hi,0.))
    return limits


def weighted_sum(terms):
    """Minkowski sum of positively weighted convex polygons by merging edge directions."""
    origins=[]
    segments=[]
    for weight,poly in terms:
        if weight<=0:
            continue
        if not poly:
            return ()
        x,z=min(poly,key=lambda p:(p[1],p[0]))
        origins.append((weight*x,weight*z))
        for _,(u,v) in edges(poly):
            if u or v:
                segments.append((atan2(v,u)%tau,u*weight,v*weight))
    if not origins:
        return ()
    x,z=(fsum(vals) for vals in zip(*origins))
    points=[(x,z)]
    for _,u,v in sorted(segments)[:-1]:
        x+=u
        z+=v
        points.append((x,z))
    return hull(points)


def capture_region(contacts,terminal,height,gravity):
    """Backward reachability for a fixed-height linear inverted pendulum.

    For each interval with constant center of pressure p, xi=x+v/omega and
    xi_start=(1-exp(-omega*dt))*p+exp(-omega*dt)*xi_end. End in a fixed stance.
    A missing contact has no such solution model. Never carry a phantom foot.
    """
    if height<=0 or gravity<=0:
        raise ValueError("positive gravity and height required")
    omega=sqrt(gravity/height)
    remaining=1.
    terms=[]
    for dt,poly in contacts:
        if dt<=0:
            raise ValueError("positive interval required")
        decay=exp(-omega*dt)
        terms.append((remaining*(1-decay),poly))
        remaining*=decay
    terms.append((remaining,terminal))
    return weighted_sum(terms)


def capture_point(position, velocity, height, gravity):
    scale=sqrt(height/gravity)
    return tuple(x+v*scale for x,v in zip(position,velocity,strict=True))
