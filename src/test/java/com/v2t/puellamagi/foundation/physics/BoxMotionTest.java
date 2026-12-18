package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class BoxMotionTest {
    private static final 弹性碰撞 MATERIAL = new 弹性碰撞(.4);
    private static final List<AABB> FLOOR = List.of(new AABB(-50,-1,-50,50,0,50));

    @Test public void offsetImpulseSharesEnergyAndReversesSpin() {
        var a = new 盒体运动(new Vec3(.25,.8,.25));
        var b = new 盒体运动(new Vec3(.25,.8,.25));
        var hit = new Vec3(0,0,.4);
        var v = a.施加(Vec3.ZERO,new Vec3(0,.4,0),hit);
        b.施加(Vec3.ZERO,new Vec3(0,-.4,0),hit);
        assertTrue(a.角速度().x>0);
        assertEquals(-a.角速度().x,b.角速度().x,1e-6);
        assertEquals(hit.lengthSqr(),v.lengthSqr()+a.角速度().lengthSqr()*(.8*.8+.25*.25*2)/18,1e-7);
    }

    @Test public void rotatingPieceSettlesOnFloorThenFallsWhenRemoved() {
        var body = new 盒体运动(new Vec3(.25,.8,.25));
        Vec3 c=new Vec3(0,2,0), v=body.施加(Vec3.ZERO,new Vec3(0,.4,0),new Vec3(.06,.03,.35));
        for(int i=0;i<90;i++) {
            var result=body.推进(c,v,.04,MATERIAL,FLOOR,p->.6);
            v=result.速度();
            c=result.中心();
            assertTrue(body.包围盒(c).minY>=-1e-6);
        }
        assertEquals(0,body.包围盒(c).minY,1e-6);
        assertEquals("velocity "+v+" spin "+body.角速度(),0,v.length()+body.角速度().length(),1e-6);
        assertTrue(body.推进(c,v,.04,MATERIAL,List.of(),p->.6).中心().y<c.y);
    }

    @Test public void wallStopsFastMotion() {
        var body=new 盒体运动(new Vec3(.2,.3,.3));
        var wall=List.of(new AABB(1,-3,-3,2,3,3));
        var out=body.推进(Vec3.ZERO,new Vec3(2,0,0),.04,MATERIAL,wall,p->.6);
        assertTrue(body.包围盒(out.中心()).maxX<=1.000001);
        assertTrue(out.速度().x<0);
        assertTrue(out.速度().length()<2);
    }

    @Test public void flatLandingDoesNotSlideOrSpin() {
        var body=new 盒体运动(new Vec3(.2,.6,.2));
        Vec3 c=new Vec3(0,1,0),v=Vec3.ZERO;
        for(int i=0;i<60;i++){
            var out=body.推进(c,v,.04,MATERIAL,FLOOR,p->.6);
            c=out.中心(); v=out.速度();
        }
        assertTrue(c.toString(),c.horizontalDistance()<.01);
        assertEquals(.3,c.y,.003);
        assertEquals(0,body.角速度().length(),.001);
    }

    @Test public void overhangTipsOffStep() {
        var body=new 盒体运动(new Vec3(.75,.25,.3));
        var step=List.of(new AABB(-2,0,-2,0,1,2), FLOOR.getFirst());
        Vec3 c=new Vec3(.16,1.125,0),v=Vec3.ZERO;
        for(int i=0;i<50;i++){
            var out=body.推进(c,v,.04,MATERIAL,step,p->.6);
            c=out.中心(); v=out.速度();
        }
        assertTrue(c.toString(),c.y<.5);
    }

    @Test public void angularVelocityCarriesOppositeSidesInOppositeDirections() {
        var motion=new 分离运动(new Vec3(0,0,.25),new Vec3(0,.5,0),Vec3.ZERO,null);
        assertEquals(0,motion.点速度(new Vec3(.5,0,0)).z,1e-8);
        assertEquals(.5,motion.点速度(new Vec3(-.5,0,0)).z,1e-8);
    }

    @Test public void waveSpreadsWithoutRandomness() {
        var wave = new 分离运动(Vec3.ZERO,Vec3.ZERO,new Vec3(0,0,1),new Vec3(0,0,-1));
        var size = new Vec3(.2,.5,.2);
        var box = new AABB(.2,-.5,-.1,.4,0,.1);
        var up = new Vec3(0,1,0);
        var right = wave.分离(new 盒体运动(size),box,Vec3.ZERO,up,.35);
        var left = wave.分离(new 盒体运动(size),box.move(-.6,0,0),Vec3.ZERO,up,.35);
        var far = wave.分离(new 盒体运动(size),box.move(0,0,1),Vec3.ZERO,up,.35);
        assertEquals(-right.x,left.x,1e-8);
        assertTrue(right.x>0 && far.length()<right.length());
        assertEquals(right,wave.分离(new 盒体运动(size),box,Vec3.ZERO,up,.35));
    }

    @Test public void floorSeamCannotCreateSidewaysMomentum() {
        var floor=List.of(new AABB(-2,-1,-2,0,0,2),new AABB(0,-1,-2,2,0,2));
        var box=new 盒体运动(new Vec3(.25,.7,.25));
        var fall=box.推进(new Vec3(.04,.55,0),new Vec3(0,-.3,0),.04,MATERIAL,floor,p->.6);
        assertEquals(0,fall.速度().horizontalDistance(),1e-6);
        assertEquals(0,box.角速度().length(),1e-6);
    }

    @Test public void looseBodiesExchangeMomentumWithoutCreatingEnergy() {
        var a=new 盒体运动(new Vec3(.4,.4,.4));
        var b=new 盒体运动(new Vec3(.2,.2,.2));
        var out=a.互碰(Vec3.ZERO,new Vec3(.2,0,0),b,new Vec3(.29,0,0),Vec3.ZERO,MATERIAL,.04);
        assertNotNull(out);
        double x=out.本体().速度().x, y=out.对方().速度().x;
        assertEquals(8*.2,8*x+y,1e-8);
        assertTrue(8*x*x+y*y<8*.2*.2);
        assertEquals(.01,out.对方().位移().x-out.本体().位移().x,1e-6);
        assertTrue(y>x);
    }

    @Test public void initialOverlapDoesNotLaunchStationaryPieces() {
        var a=new 盒体运动(new Vec3(.4,.4,.4));
        var b=new 盒体运动(new Vec3(.4,.4,.4));
        var out=a.互碰(Vec3.ZERO,Vec3.ZERO,b,new Vec3(0,0,.35),Vec3.ZERO,MATERIAL,.04);
        assertEquals(Vec3.ZERO,out.本体().速度());
        assertEquals(Vec3.ZERO,out.对方().速度());
    }

    @Test public void densityAffectsMomentumButNotFreeFall() {
        var shape = new Vec3(1,1,1);
        var light = new 盒体运动(shape);
        var dense = new 盒体运动(shape,Vec3.ZERO,new 质量属性(1,3));
        assertEquals(1,light.物性().质量(),1e-8);
        assertEquals(.75,dense.物性().取体积(.25).质量(),1e-8);
        var a = light.推进(Vec3.ZERO,Vec3.ZERO,.04,MATERIAL,List.of(),p->.6);
        var b = dense.推进(Vec3.ZERO,Vec3.ZERO,.04,MATERIAL,List.of(),p->.6);
        assertEquals(a.速度(),b.速度());
        var hit=light.互碰(Vec3.ZERO,new Vec3(.4,0,0),dense,new Vec3(.99,0,0),Vec3.ZERO,MATERIAL,.04);
        assertEquals(.4,hit.本体().速度().x+3*hit.对方().速度().x,1e-8);
    }
}
