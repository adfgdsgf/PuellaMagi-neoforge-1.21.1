"""Bounded episodic recall. Only executed transitions are observations."""
from collections import deque
from dataclasses import dataclass
import numpy as np
from pose_dynamics import TICK
from motion_measure import MaterialPoints


@dataclass(frozen=True)
class Situation:
    center: np.ndarray
    rotation: np.ndarray
    features: np.ndarray
    command: np.ndarray


@dataclass(frozen=True)
class Episode:
    before: Situation
    program: np.ndarray
    travel: np.ndarray
    velocity: np.ndarray

    def estimate(self,now,request):
        # Express the old outcome in the current body frame, then score the current request.
        world=now.rotation.T
        mismatch=self.before.features-now.features
        return float(mismatch@mismatch)+request.error(
            now.center,now.center+self.travel@world,self.velocity@world)


class MotionMemory:
    """One body, one coordinate system. Never transfer raw joint arrays between assemblies."""
    def __init__(self,search,capacity):
        self.search=search
        self.sensor=MaterialPoints(search.a)
        self.history=deque(maxlen=capacity)

    def sense(self,state):
        a=self.search.a
        d=a.sample(state)
        center=d.subtree_com[1].copy()
        rotation=d.xmat[1].reshape(3,3).copy()
        points,step=self.sensor.points(d)
        # Translation along the floor and yaw must not change the similarity of a pose.
        origin=center.copy()
        origin[1]=0.
        span=self.search.window
        gravity=a.model.opt.gravity*(TICK*span)**2/2
        grip=np.linalg.norm(gravity)*a.model.geom_friction[0,0]
        features=np.concatenate((((points-origin)@rotation*self.sensor.scale).ravel(),
                                 (step@rotation*self.sensor.scale*span).ravel(),
                                 gravity@rotation,[grip]))
        return Situation(center,rotation,features,a.model.qpos_spring.copy())

    def remember(self,before,program,samples):
        centers=np.array([s["center"] for s in samples])
        steps=np.array([s["step"] for s in samples])
        if len(program)!=self.search.window or len(samples)!=len(program):
            raise ValueError("incomplete executed transition")
        self.history.append(Episode(before,program.copy(),(centers-before.center)@before.rotation,
                                    steps@before.rotation))

    def recall(self,now,request):
        return min(reversed(self.history),key=lambda e:e.estimate(now,request),default=None)

    def adapt(self,now,episode):
        if episode is None:
            return None
        if np.array_equal(now.command,episode.before.command):
            return episode.program.copy()
        # Re-approach the recorded destination within the current rate envelope.
        return self.search.repertoire.move(now.command,episode.program[-1],self.search.window)
