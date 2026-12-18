package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.api.destruction.破坏切面;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class GeometryCutTest {
    private static final AABB REGION=new AABB(-4,-4,-4,4,4,4);

    private static List<残缺多边形> box(float radius) {
        var mesh=new ArrayList<残缺多边形>();
        for(int i=0;i<3;i++) for(int sign:new int[]{1,-1}) {
            var verts=new ArrayList<残缺顶点>();
            for(int v:new int[]{0,1,3,2}) {
                var p=new Vector3f().setComponent(i,radius*sign)
                        .setComponent((i+1)%3,(v%2==0 ? -1 : 1)*radius)
                        .setComponent((i+2)%3,(v<2 ? -1 : 1)*radius);
                verts.add(new 残缺顶点(p.x,p.y,p.z,0,0));
            }
            mesh.add(new 残缺多边形(verts,new Vector3f().setComponent(i,sign)));
        }
        return mesh;
    }

    private static 破坏切面 cut(float height,int id) {
        return new 破坏切面(new Vec3(0,height,0),new Vec3(0,1,0),REGION,id,"test",0);
    }

    @Test public void successiveCutsOnlyRemoveRemainingVolume() {
        var pose=new Matrix4f();
        var first=定型切割.分开(box(1),cut(-.25f,1),pose);
        var next=定型切割.分开(first.保留(),cut(.25f,2),pose);
        var chip=定型切割.包围盒(next.掉落(),pose);
        assertEquals(-.25,chip.minY,1e-6);
        assertEquals(.25,chip.maxY,1e-6);
        assertEquals(6,next.掉落().size());
        assertEquals(6,next.保留().size());
        assertTrue(定型切割.分开(next.保留(),cut(.25f,3),pose).掉落().isEmpty());
        assertTrue(定型切割.分开(next.保留(),cut(0,4),pose).掉落().isEmpty());
    }

    @Test public void innerAndOuterLayersMeetSameWorldPlane() {
        var pose=new Matrix4f().translate(.25f,.4f,0).rotateX(.48f).scale(-.5f,-1.5f,2f);
        for (float thickness:new float[]{1f,1.2f}) {
            var cut=定型切割.分开(box(thickness),cut(.1f,1),pose);
            var frozen=定型切割.冻结(cut.掉落(),pose);
            assertEquals(.1,定型切割.包围盒(cut.保留(),pose).minY,1e-5);
            assertEquals(.1,定型切割.包围盒(frozen,new Matrix4f()).maxY,1e-5);
            assertTrue(cut.保留().getLast().法线.dot(cut.掉落().getLast().法线)<-.999f);
        }
    }

    @Test public void coordinatePullbackPreservesTheObliquePlane() {
        var transform=new Matrix4f().translation(.2f,-.3f,.1f).rotateY(.8f).scale(.5f,2f,-.8f);
        var normal=new Vec3(.2,1,-.5).normalize();
        var plane=new 破坏切面(Vec3.ZERO,normal,REGION,1,"test",0);
        var pieces=定型切割.分开(box(1),plane,transform);
        for (var v:pieces.保留().getLast().顶点列表) {
            var pos=transform.transformPosition(new Vector3f(v.x,v.y,v.z));
            assertEquals(0,normal.dot(new Vec3(pos.x,pos.y,pos.z)),1e-5);
        }
    }

    @Test public void gapBetweenLayeredPartsDoesNotDisappearWhenRotating() {
        for (int angle=0;angle<180;angle+=5) {
            var pieces=new 掉落件推导器();
            for (int side:new int[]{-1,1}) {
                var transform=new Matrix4f().rotateY((float)Math.toRadians(angle)).translate(side*.1875f,0,0);
                pieces.加入("shell"+side,定型切割.冻结(box(.15625f),transform),false);
                pieces.加入("inner"+side,定型切割.冻结(box(.125f),transform),true);
            }
            var groups=pieces.分组();
            assertEquals("angle "+angle,2,groups.size());
            for (var piece:groups) {
                assertEquals(2,piece.名单().size());
                assertEquals(.25*.25*.25,piece.体积(),1e-7);
            }
        }
    }
}
