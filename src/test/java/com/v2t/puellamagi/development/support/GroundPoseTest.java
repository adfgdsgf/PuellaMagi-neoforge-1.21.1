package com.v2t.puellamagi.development.support;

import org.joml.Vector3f;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class GroundPoseTest {
    private static final GroundPose.Floor PLANE=(x,z)->true;

    private static GroundPose.Shape body(int mask) {
        var points=new ArrayList<Vector3f>();
        for(int i=0;i<4;i++) {
            float x=(i%2==0 ? -1 : 1), z=(i<2 ? -1 : 1);
            if ((mask & (1<<i))!=0) points.add(new Vector3f(x,0,z));
            points.add(new Vector3f(x,.5f,z));
            points.add(new Vector3f(x,1,z));
        }
        return new GroundPose.Shape(points,new Vector3f(0,.75f,0),1);
    }

    @Test public void threeContactsCanSupportTheSameCenter() {
        var solver=new GroundPose();
        for(int i=0;i<100;i++) solver.tick(body(14),.08f,PLANE);
        assertEquals(1,solver.matrix(1).m11(),1e-5f);
        assertEquals(0,solver.matrix(1).m31(),1e-5f);
    }

    @Test public void suspendedShapeFallsWithoutSnappingToGroundOrStandingBackUp() {
        var solver=new GroundPose();
        var shape=body(0);
        solver.tick(shape,.08f,PLANE);
        assertTrue(solver.matrix(1).m31()<0 && solver.matrix(1).m31()>-.5f);
        for(int i=0;i<40;i++) solver.tick(shape,.08f,PLANE);
        assertEquals(-.5f,solver.matrix(1).m31(),1e-4f);
        assertEquals(1,solver.matrix(1).m11(),1e-5f);
    }

    @Test public void mirroredGapsTiltInOppositeDirectionsAndKeepGroundContact() {
        for(int mask : new int[]{3,12}) {
            var solver=new GroundPose();
            var shape=body(mask);
            for(int i=0;i<80;i++) solver.tick(shape,.08f,PLANE);
            var pose=solver.matrix(1);
            assertTrue((mask==3 ? -1 : 1)*pose.m21()>.1f);
            double lowest=shape.vertices().stream().mapToDouble(p->pose.transformPosition(new Vector3f(p)).y).min().orElseThrow();
            assertEquals(0,lowest,.01);
            var before=solver.matrix(1);
            solver.tick(shape,.08f,null);
            assertTrue(before.equals(solver.matrix(1),1e-5f));
        }
    }

    @Test public void patchHandlesCollinearAndRepeatedPoints() {
        var points=new ArrayList<>(List.of(new Vector3f(2,0,1),new Vector3f(2,0,-1),new Vector3f(2,0,-1)));
        assertEquals(new Vector3f(2,0,0),SupportPolygon.nearest(points));
    }
}
