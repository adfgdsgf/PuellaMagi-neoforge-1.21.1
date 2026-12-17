package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.Assert.*;

public class ContactMotionTest {
    private static final Vec3 A = new Vec3(-3,1,0), B = new Vec3(3,1,0);
    private static final Vec3 X = new Vec3(1,0,0), Z = new Vec3(0,0,1);
    private static final double EPS = 1e-8;
    private static final 张力 spring = new 张力(.84,.72,new 受拉材料.截面(new 受拉材料(5,1),1));
    private static final 绕线路径.障碍 empty = new 绕线路径.障碍() {
        public Optional<AABB> 首个(Vec3 a, Vec3 b) { return Optional.empty(); }
        public boolean 空闲(Vec3 point) { return true; }
    };

    private static AABB box(double x,double z) { return AABB.ofSize(new Vec3(x,1,z),1,2,1); }

    private static 受载路径 hit(double x) {
        return 受载路径.求解(A,B,List.of(),List.of(new 横向接触(0,1,false)),i->box(x,.25),empty).orElseThrow();
    }

    private static 张力.结果 solve(受载路径 path,Vec3 start,Vec3 end,Vec3 body,double rest,double reel) {
        return spring.求解(new 张力.端(path.起点(),start,0),new 张力.端(path.终点(),end,0),
                path.支点(),rest,path.受力().stream().map(pt->pt.侧压(body,1)).toList(),reel);
    }

    @Test public void 侧压弧只算承载不重复算作地形摩擦() {
        var path = hit(0);
        assertFalse(path.支点().isEmpty());
        assertTrue(path.地形索引().isEmpty());
        assertEquals(1,绕线传动.有效行程(path,Z,.35),EPS);
        var pivot = B.add(-.5,0,0);
        var mixed = 受载路径.求解(A,B,List.of(pivot),List.of(new 横向接触(0,1,false)),
                id -> box(0,.25),empty).orElseThrow();
        assertFalse(mixed.受力().isEmpty());
        assertEquals(1,mixed.地形索引().size());
        assertEquals(pivot,mixed.点(mixed.地形索引().getFirst()));
    }

    @Test public void 撞向静线与移动的线扫过静物等价() {
        var v=Z.scale(.45);
        var p=hit(0);
        var incoming=solve(p,Vec3.ZERO,Vec3.ZERO,v,6,0);
        var swept=solve(p,v.reverse(),v.reverse(),Vec3.ZERO,6,0);
        assertEquals(incoming.拉力(),swept.拉力(),EPS);
        var c=swept.接触().getFirst();
        assertEquals(.45,c.运动().法向速度(),EPS);
        assertEquals(0,c.沿线速度(),EPS);
        assertEquals(0,c.位置().distanceTo(new Vec3(0,1,.75)),EPS);
        assertEquals(incoming.接触().getFirst().法向力(),c.法向力(),EPS);
        assertEquals(incoming.接触().getFirst().增速().z,c.增速().z,EPS);
        assertTrue(c.增速().z<0);
    }

    @Test public void 共同平移没有虚假压入和抽动() {
        var p=hit(1.6);
        var v=new Vec3(.25,0,-.38);
        var result=solve(p,v,v,v,6,0);
        var c=result.接触().getFirst();
        assertEquals(0,c.运动().法向速度(),EPS);
        assertEquals(0,c.沿线速度(),EPS);
        assertEquals(solve(p,Vec3.ZERO,Vec3.ZERO,Vec3.ZERO,6,0).拉力(),result.拉力(),EPS);
    }

    @Test public void 沿线抽动保留方向且不会凭空增加侧向压力() {
        var p=hit(0);
        for (double speed:new double[]{-.4,.25}) {
            var c=solve(p,Vec3.ZERO,Vec3.ZERO,X.scale(speed),6,0).接触().getFirst();
            assertEquals(0,c.运动().法向速度(),EPS);
            assertEquals(speed*p.受力().getFirst().入向().x,c.沿线速度(),EPS);
            assertEquals(0,c.增速().x,EPS);
            assertEquals(solve(p,Vec3.ZERO,Vec3.ZERO,Vec3.ZERO,6,0).接触().getFirst().法向力(),c.法向力(),EPS);
        }
    }

    @Test public void 收线只计一次且停止抽动后仍能持续施压() {
        var p=hit(0);
        var still=solve(p,Vec3.ZERO,Vec3.ZERO,Vec3.ZERO,6,0);
        var reel=solve(p,Vec3.ZERO,Vec3.ZERO,Vec3.ZERO,6,.24);
        var held=solve(p,Vec3.ZERO,Vec3.ZERO,Vec3.ZERO,5.76,0);
        assertEquals(.24*Math.sqrt(.84/6),reel.拉力()-still.拉力(),EPS);
        assertEquals(.12,reel.接触().getFirst().沿线速度(),EPS);
        assertEquals(0,reel.接触().getFirst().运动().法向速度(),EPS);
        assertTrue(held.接触().getFirst().法向力()>still.接触().getFirst().法向力());
        assertEquals(0,held.接触().getFirst().沿线速度(),EPS);
        assertEquals(0,solve(p,Vec3.ZERO,Vec3.ZERO,Vec3.ZERO,8,.3).接触().getFirst().法向力(),EPS);
    }

    @Test public void 单端移动时近端和远端扫速不同且地形支点阻隔横向速度() {
        var near=solve(hit(-1),Z.reverse(),Vec3.ZERO,Vec3.ZERO,6,0).接触().getFirst();
        var far=solve(hit(1),Z.reverse(),Vec3.ZERO,Vec3.ZERO,6,0).接触().getFirst();
        assertTrue(near.运动().法向速度()>far.运动().法向速度());
        var mid=受载路径.求解(A.subtract(X),B,List.of(A),List.of(new 横向接触(1,1,false)),id->box(0,.25),empty).orElseThrow();
        var c=solve(mid,Z.reverse(),Vec3.ZERO,Vec3.ZERO,7,.21).接触().getFirst();
        assertEquals(0,c.运动().法向速度(),EPS);
        assertTrue(c.沿线速度()>0);
    }

    @Test public void 上刻空载的线扫过静止目标并从正确一侧受力() {
        for (int sign:new int[]{-1,1}) {
            var d=Z.scale(sign);
            var last=受载路径.空载(A.add(d),B.add(d),List.of());
            var scan=new 接触跟踪(last,4);
            var span=scan.跨段(0,new 横向接触.跨段(A,B));
            var body=box(0,sign*.75);
            span.采集(1,body,Vec3.ZERO);
            assertEquals(List.of(new 横向接触(0,1,sign<0)),scan.选取(16));
            var path=受载路径.求解(A,B,List.of(),scan.选取(16),i->body,empty).orElseThrow();
            var c=solve(path,d.reverse(),d.reverse(),Vec3.ZERO,6,0).接触().getFirst();
            assertTrue(c.运动().法向速度()>0);
            assertTrue(c.增速().dot(d)<0);
        }
    }

    @Test public void 传送不会产生跨空间碰撞() {
        var d=Z.scale(8);
        var scan=new 接触跟踪(受载路径.空载(A.add(d),B.add(d),List.of()),4);
        var span=scan.跨段(0,new 横向接触.跨段(A,B));
        assertFalse(span.连续());
        span.采集(2,box(0,.15),Vec3.ZERO);
        assertTrue(scan.选取(16).isEmpty());
    }

    @Test public void 对向多目标各自保留受力位置和速度() {
        var path=受载路径.求解(A,B,List.of(),List.of(new 横向接触(0,2,true),new 横向接触(0,1,false)),
                i->i==1 ? box(-1,.25):box(1,-.25),empty).orElseThrow();
        var loads=path.受力().stream().map(pt->pt.侧压(Z.scale(pt.接触().反向()?-.3:.2),1)).toList();
        var result=spring.求解(new 张力.端(A,Vec3.ZERO,0),new 张力.端(B,Vec3.ZERO,0),path.支点(),6,loads,0);
        assertEquals(2,result.接触().size());
        var left=result.接触().getFirst();
        var right=result.接触().getLast();
        assertTrue(left.位置().x<0 && right.位置().x>0);
        assertTrue(left.运动().法向速度()>0 && right.运动().法向速度()>0);
        assertTrue(left.增速().z<0 && right.增速().z>0);
        assertNotEquals(left.运动().法向速度(),right.运动().法向速度(),EPS);
    }
}
