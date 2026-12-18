"""Extract relative joint ranges. Keep no frame labels, gait period or timing across groups."""
from dataclasses import dataclass
import numpy as np
from infer import EPSILON
from motion_space import JointGeometry, rigid_groups


def arc(q,r):
    # A quaternion and its negative represent the same rotation.
    dot=np.abs(np.sum(q*r,axis=-1))
    norms=np.linalg.norm(q,axis=-1)*np.linalg.norm(r,axis=-1)
    return 2*np.arccos(np.clip(dot/norms,0.,1.))


@dataclass(frozen=True)
class Range:
    columns: np.ndarray
    dofs: np.ndarray
    weights: np.ndarray
    poses: np.ndarray
    translation: float
    rotation: float

    @classmethod
    def extract(cls,a,recording,group):
        columns=np.array([np.arange(a.model.nq)[a.channels[k]] for k in group])
        weights=np.array([recording.segments[k].volume for k in group])
        weights/=weights.sum()
        values=a.targets[:,columns]
        # Adjacent pairs calibrate only a rate limit. Never cross between recordings.
        clips=values.reshape(2,a.steps,len(group),7)
        centers=np.einsum("k,ntkj->ntj",weights,clips[...,:3])
        linear=np.max(np.linalg.norm(np.diff(centers,axis=1),axis=2))
        angular=np.max(arc(clips[:,1:,0,3:],clips[:,:-1,0,3:]))
        # Two distinct static poses in different clips do not establish a path between them.
        # Reject endpoints that require motion along a coordinate with no observed rate.
        allowed=np.ones(len(values),dtype=bool)
        origin=a.rest[columns]
        if linear==0:
            shifts=np.einsum("k,nkj->nj",weights,values[:,:,:3]-origin[:,:3])
            allowed&=np.linalg.norm(shifts,axis=1)<=EPSILON
        if angular==0:
            allowed&=arc(values[:,0,3:],origin[0,3:])<=EPSILON
        poses=np.unique(values[allowed],axis=0)
        if not len(poses):
            raise ValueError("reference missing from relative pose set")
        coordinates=a.model.jnt_qposadr[a.model.dof_jntid]
        dofs=np.flatnonzero(np.isin(coordinates,columns))
        return cls(columns,dofs,weights,poses,float(linear),float(angular))

    def duration(self,start,end):
        displacement=self.weights@(end[:,:3]-start[:,:3])
        length=np.linalg.norm(displacement)
        angle=arc(start[0,3:],end[0,3:])
        def travel(distance,rate):
            if rate:
                return distance/rate
            if distance>EPSILON:
                raise ValueError("no observed transition for this coordinate")
            return 0.
        return max(travel(length,self.translation),travel(angle,self.rotation))


class Repertoire:
    def __init__(self,a,recording):
        groups=rigid_groups(a,recording,a.channels)
        self.geometry=JointGeometry(a,recording,groups)
        self.ranges=[Range.extract(a,recording,g) for g in groups]
        self.rest=a.rest.copy()

    def move(self,start,destination,steps):
        # Keep the same interpolation on all members of a rigid group. Cap each group
        # separately so one nearly stationary joint cannot stall the whole body.
        rates=np.zeros(self.geometry.assembly.model.nv)
        for joint in self.ranges:
            cols=joint.columns
            duration=max(steps,joint.duration(start[cols],destination[cols]))
            rates[joint.dofs]=1./duration
        return np.array([self.geometry.interpolate(start,destination,t+1,rates) for t in range(steps)])

    def propose(self,start,steps,draws,rng):
        # The same candidates are offered for every requested direction, including zero.
        yield np.tile(start,(steps,1))
        if not self.ranges:
            return
        if not np.array_equal(start,self.rest):
            yield self.move(start,self.rest,steps)
        candidates=np.tile(start,(draws,1))
        for joint in self.ranges:
            strata=(rng.permutation(draws)+rng.random(draws))/draws
            indices=(strata*len(joint.poses)).astype(int)
            candidates[:,joint.columns]=joint.poses[indices]
        for destination in candidates:
            yield self.move(start,destination,steps)
