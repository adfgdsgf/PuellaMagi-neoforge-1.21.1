"""Quadrature for a uniformly dense collection of boxes. No support or up-axis labels."""
from itertools import product
import numpy as np
import mujoco as mj
from pose_dynamics import TICK


class MaterialPoints:
    """Integrate displacement and velocity error over all material, including rotation."""
    def __init__(self,assembly):
        m=assembly.model
        self.geom=list(assembly.sources)
        if not np.all(m.geom_type[self.geom]==mj.mjtGeom.mjGEOM_BOX):
            raise ValueError("this quadrature requires box solids")
        self.body=m.geom_bodyid[self.geom]
        self.sources=tuple(assembly.sources[g] for g in self.geom)
        sizes=m.geom_size[self.geom]
        # Two Gauss points per coordinate integrate the squared error of rigid motion exactly.
        nodes=np.array(list(product((-1.,1.),repeat=3)))/np.sqrt(3.)
        self.local=sizes[:,None,:]*nodes
        volume=sizes.prod(axis=1)
        self.weights=volume/volume.sum()/len(nodes)
        self.scale=np.sqrt(self.weights[:,None,None])

    def points(self,d):
        rotations=d.geom_xmat[self.geom].reshape(-1,3,3)
        xyz=d.geom_xpos[self.geom,None,:]+self.local@rotations.swapaxes(1,2)
        twist=d.cvel[self.body,None,:]
        velocity=twist[:,:,3:]+np.cross(twist[:,:,:3],xyz-d.subtree_com[1])
        return xyz,velocity*TICK

    def motion(self,d):
        # Material point displacements per tick in world coordinates.
        return (self.points(d)[1]*self.scale).ravel()

    def indices(self,keys):
        # Same ordering as __call__: quantity, solid, quadrature point, coordinate.
        shape=(2,*self.local.shape)
        slots=np.arange(np.prod(shape)).reshape(shape)
        return slots[:,[k in keys for k in self.sources]].ravel()

    def __call__(self,d):
        xyz,step=self.points(d)
        return np.concatenate(((xyz*self.scale).ravel(),(step*self.scale).ravel()))
