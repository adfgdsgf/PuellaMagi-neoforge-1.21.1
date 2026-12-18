"""Convert anonymous rigid corner trajectories into local rigid links. No anatomical labels."""
from dataclasses import dataclass
import numpy as np

from infer import EPSILON


@dataclass(frozen=True)
class Solid:
    offset: np.ndarray
    axes: np.ndarray
    half: np.ndarray


@dataclass(frozen=True)
class Segment:
    key: str
    volume: float
    centers: np.ndarray
    rotations: np.ndarray
    solids: tuple


def fit(key,track):
    """An oriented box defines the change in basis. Verify it on every other corner."""
    raw=np.asarray(track,dtype=float).reshape(len(track),-1,8,3)
    if not np.isfinite(raw).all():
        raise ValueError("non-finite geometry")
    basis=raw[:,:,(1,2,4),:]-raw[:,:,:1,:]
    lengths=np.linalg.norm(basis,axis=-1)
    valid=(lengths[0]>EPSILON).all(axis=-1)
    if not valid.any():
        return None
    raw,basis,lengths=raw[:,valid],basis[:,valid],lengths[:,valid]
    mass=lengths[0].prod(axis=1)
    center=np.average(raw.mean(axis=2),axis=1,weights=mass)
    axes=(basis/lengths[:,:,:,None]).swapaxes(-1,-2)
    # A reflection changes the sign of a box axis but not its occupied volume.
    axes[...,2]*=np.where(np.linalg.det(axes)<0,-1.,1.)[...,None]
    reference=axes[:,int(mass.argmax())]
    rotations=reference@reference[0].T
    original=raw[0]-center[0]
    predicted=original.reshape(-1,3)@rotations.swapaxes(-1,-2)+center[:,None,:]
    if np.max(np.abs(predicted-raw.reshape(len(raw),-1,3)))>EPSILON:
        raise ValueError("non-rigid or rescaled boxes")
    solids=tuple(Solid(p,r,h) for p,r,h in zip(original.mean(axis=1),axes[0],lengths[0]/2))
    return Segment(key,float(mass.sum()),center,rotations,solids)


class Recording:
    def __init__(self,frames):
        inputs={}
        for f in frames:
            seq=inputs.setdefault(f["input"],[])
            if f["tick"]!=len(seq):
                raise ValueError("nonconsecutive sample")
            seq.append({p["id"]:p["coords"] for p in f["parts"]})
        idle,walk=inputs["idle"],inputs["walk"]
        if len(idle)!=len(walk) or any(s.keys()!=idle[0].keys() for s in idle+walk):
            raise ValueError("part visibility varies")
        self.steps=len(idle)
        self.segments={}
        for key in idle[0]:
            item=fit(key,[s[key] for s in idle+walk])
            if item is not None:
                self.segments[key]=item
        self.floor=min(min(p[1::3]) for p in idle[0].values())

    def assembly(self,removed):
        omit={key for group in removed for key in group.split("+")}
        if not omit<=self.segments.keys():
            raise ValueError("missing solid in support group")
        keep=[p for k,p in self.segments.items() if k not in omit]
        if not keep:
            raise ValueError("no surviving solids")
        # Choose a coordinate frame, never a fixed world anchor. Strip all rigid world motion.
        root=max(keep,key=lambda p:p.volume)
        inverse=root.rotations.swapaxes(-1,-2)
        links=[]
        for part in keep:
            offset=np.einsum("nij,nj->ni",inverse,part.centers-root.centers)
            rotation=inverse@part.rotations
            moving=(np.max(np.abs(offset-offset[0]))>EPSILON or
                    np.max(np.abs(rotation-np.eye(3)))>EPSILON)
            links.append((part,offset,rotation,moving))
        return root,links
