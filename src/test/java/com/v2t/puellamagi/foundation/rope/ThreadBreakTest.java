package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class ThreadBreakTest {
    private final Vec3 a = Vec3.ZERO;
    private final Vec3 b = new Vec3(1, 0, 0);
    private final Vec3 c = new Vec3(1, 0, 2);
    private final Vec3 d = new Vec3(5, 0, 2);

    @Test public void 两端沿原路径从断口回弹() {
        var path = new 弧长路径(List.of(a,b,c,d));
        assertEquals(List.of(a,b,b.lerp(c,.5)),path.截取(0,2));
        assertEquals(List.of(d,c,b.lerp(c,.5)),path.截取(path.长度(),2));
        assertEquals(new Vec3(1.5,0,2),path.位置(path.长度()*.5));
    }

    private final 碰撞场景 地面 = 碰撞场景.空.包含(new AABB(-8,-2,-8,8,0,8));

    @Test public void 固定端保持跟随断头回弹下垂() {
        var root = new Vec3(0,2,0);
        var line = new 松弛线(List.of(root,root.add(1,0,0)),1,松弛线.首端.挂点,new 断裂运动(.2,Vec3.ZERO,.3));
        line.推进(root,地面);
        assertTrue(line.插值(1).getLast().x<1);
        for (int i=0;i<100;i++) line.推进(root,地面);
        assertEquals(root,line.插值(1).getFirst());
        assertEquals(1,line.插值(1).getLast().y,.08);
        var moved = root.add(.125,0,0);
        line.推进(moved,地面);
        assertEquals(moved,line.插值(1).getFirst());
        assertTrue(line.插值(1).getLast().distanceTo(moved)<=1.00001);
    }

    @Test public void 恰在表面断开也能被地面托住() {
        var line = new 松弛线(List.of(a,b),1,松弛线.首端.断口,断裂运动.静止);
        for (int i=0;i<20;i++) line.推进(null,地面);
        assertTrue(line.已触地());
        for (var v : line.插值(1)) assertEquals(0,v.y,.01);
    }

    @Test public void 长残段触地后随挂点拖行并铺在地表() {
        var start = new Vec3(0,1.4,0);
        var line = new 松弛线(List.of(start,start.add(4,0,0)),4,松弛线.首端.挂点,断裂运动.静止);
        for (int i=0;i<100;i++) {
            var root = start.add(-Math.max(0,i-30)*.08,0,0);
            line.推进(root,地面);
            for (double t:new double[]{.3,1}) {
                var points = line.插值(t,root);
                assertTrue(points.stream().allMatch(v -> v.y>=0));
                assertTrue(new 弧长路径(points).长度()<=4+1e-7);
            }
        }
        var path = line.插值(1);
        assertTrue(path.getLast().x-path.getFirst().x>2);
        assertTrue(path.getLast().y<.05);
    }

    @Test public void 从眼位交到手上时侧面的障碍不能吞掉整条线() {
        for (var root : List.of(new Vec3(-.36,.78,0),new Vec3(-.194,.665,.022))) 验证绕身落地(root);
    }

    private void 验证绕身落地(Vec3 root) {
        var body = new AABB(-.3,0,-.3,.3,1.8,.3);
        var world = 地面.包含(body);
        var arc = List.of(new Vec3(0,1.55,0),new Vec3(3.53,1.2,0),new Vec3(4.53,0,0),new Vec3(4.93,0,0));
        var line = new 松弛线(arc,5.4,松弛线.首端.挂点,断裂运动.静止,.05);
        for (int i=0;i<70;i++) {
            line.推进(root,world);
            var shape = line.插值(1);
            assertTrue(shape.getLast().x > 2);
            assertTrue(new 弧长路径(shape).长度() <= 5.4 + 1e-7);
        }
        var points = line.插值(1);
        assertTrue(points.getLast().distanceTo(root)>2);
        assertTrue(new 弧长路径(points).长度()>4.5);
        assertTrue(points.stream().allMatch(v -> v.y>=.05));
        boolean outside = false;
        for (var v:points) {
            if (!body.contains(v)) outside = true;
            else assertFalse("离开挂点后不得再次穿入身体",outside);
        }
    }

    @Test public void 半砖和完整方块按同一截面托住断口() {
        for (double height : new double[]{0,.5,1}) {
            var surface = 碰撞场景.空.包含(new AABB(-1,-1,-1,0,height,1)).包含(new AABB(0,-1,-1,1,height,1));
            var line = new 松弛线(List.of(new Vec3(-.5,height,0),new Vec3(.5,height,0)),1,
                    松弛线.首端.断口,断裂运动.静止,.05);
            line.定位(null,surface);
            for (var point:line.插值(0)) assertEquals(height+.05,point.y,.001);
            for (int i=0;i<30;i++) line.推进(null,surface);
            for (var point:line.插值(1)) assertEquals(height+.05,point.y,.001);
        }
    }

    @Test public void 自由段两端一起落下且不会穿过地面() {
        var line = new 松弛线(List.of(new Vec3(0,1,0),new Vec3(1,1,0)),1,松弛线.首端.断口,断裂运动.静止);
        for (int i=0;i<20;i++) line.推进(null,地面);
        for (var point : line.插值(1)) assertEquals(0,point.y,.01);
    }

    @Test public void 着地后移动挂点不能凭空增加线长() {
        var root = new Vec3(0,1,0);
        var line = new 松弛线(List.of(root,root.add(1,0,0),root.add(1,0,1)),2,松弛线.首端.挂点,断裂运动.静止);
        for (int i=0;i<40;i++) {
            line.推进(i<10 ? root : root.add(.35,0,0),地面);
            for (double t : new double[]{.25,.75,1}) {
                var points = line.插值(t);
                assertTrue(new 弧长路径(points).长度()<=2+1e-8);
                assertTrue(points.stream().allMatch(v -> v.y>=0));
            }
        }
        assertTrue(line.已触地());
        var wrist = root.add(.8,.3,0);
        var frame = line.插值(.5,wrist);
        assertEquals(wrist,frame.getFirst());
        assertTrue(new 弧长路径(frame).长度()<=2+1e-8);
    }

    @Test public void 从相反方向击断会带来相反的侧向速度() {
        var material = new com.v2t.puellamagi.foundation.physics.受拉材料(1,1);
        var section = new com.v2t.puellamagi.foundation.physics.受拉材料.截面(material,1);
        for (int sign : new int[]{-1,1}) {
            var release = 断裂运动.释放(section,0,1,1,new Vec3(0,0,sign),.15);
            var root = new Vec3(0,1,0);
            var line = new 松弛线(List.of(root,root.add(1,0,0)),1,松弛线.首端.挂点,release);
            line.推进(root,地面);
            assertTrue(line.插值(1).getLast().z*sign>0);
            assertEquals(0,release.回弹(),0);
        }
        var overload = 断裂运动.释放(section,1,1,1,Vec3.ZERO,.25);
        assertEquals(0,overload.压入().length(),0);
        assertTrue(overload.回弹()>0);
    }

    @Test public void 竖线受击向内甩动时停在身体表面() {
        var body = new AABB(-.325,0,-.325,.325,1.8,.325);
        var scene = 地面.包含(body);
        var root = new Vec3(0,1.55,.51);
        var line = new 松弛线(List.of(root,root.add(0,-.56,0)),.56,松弛线.首端.挂点,
                new 断裂运动(0,new Vec3(0,0,-.62),.27));
        for (int i=0;i<24;i++) {
            line.推进(root,scene);
            for (var v : line.插值(1)) assertFalse(body.contains(v));
        }
    }

    @Test public void 斜线绕过身体拐角时相邻节点之间也不能穿入() {
        var box = new AABB(-.325,0,-.325,.325,1.8,.325);
        var body = 地面.包含(box);
        var path = new java.util.ArrayList<Vec3>();
        for (int i=0;i<=20;i++) {
            double t=-1.45+i*.0725;
            path.add(new Vec3(.51*Math.sin(t),.63+i*.018,.51*Math.cos(t)));
        }
        var line = new 松弛线(path,.83,松弛线.首端.挂点,new 断裂运动(0,new Vec3(0,0,-.62),.27));
        for (int i=0;i<24;i++) {
            line.推进(path.getFirst(),body);
            var points = line.插值(1);
            for (int j=1;j<points.size();j++) {
                assertFalse(box.contains(points.get(j)));
                assertTrue(box.clip(points.get(j-1),points.get(j)).isEmpty());
            }
        }
    }
}
