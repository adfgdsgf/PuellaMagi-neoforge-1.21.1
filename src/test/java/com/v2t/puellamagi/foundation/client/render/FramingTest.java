package com.v2t.puellamagi.foundation.client.render;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class FramingTest {
    private final 跟随取景.视轴 正前 = new 跟随取景.视轴(0,0);
    private final 跟随取景 view = 跟随取景.创建(70, 16.0 / 9, .15, .35);

    @Test public void 中心自由且大角度转速受限() {
        assertEquals(new 跟随取景.转角(0,0), view.跟随(new Vec3(1,0,6),正前,4,0));
        var delta = view.跟随(new Vec3(-4,4,1),正前,4,0);
        assertTrue(delta.偏航() > 0 && delta.俯仰() < 0);
        assertEquals(4, Math.hypot(delta.偏航(), delta.俯仰()), 1e-6);
        assertTrue(view.跟随(Vec3.directionFromRotation(0,-130),new 跟随取景.视轴(179,0),4,0).偏航() > 0);
    }

    @Test public void 高速横摆按半径预判而不把切线当无限延长的直线() {
        var start = new Vec3(0,0,5);
        assertEquals(0, 跟随取景.预判(start,new Vec3(12,0,0)).distanceTo(new Vec3(5,0,0)), 1e-6);
        assertEquals(start, 跟随取景.预判(start,Vec3.ZERO));
    }

    @Test public void 拉开后从背后绕过不抢方向() {
        for (int yaw : new int[]{-179, 180, 179}) {
            var delta = view.跟随(Vec3.directionFromRotation(0,yaw).scale(6),正前,4,10);
            assertEquals(0, delta.偏航(), 0);
        }
    }

    @Test public void 不同俯仰与宽高比下绕圈八个角均在安全画幅内() {
        for (double aspect : new double[]{.75, 1, 16.0 / 9, 21.0 / 9}) {
            var frame = 跟随取景.创建(60,aspect,.12,.4);
            for (int pitch : new int[]{-45, 0, 30}) {
                var axes = new 跟随取景.视轴(16,pitch);
                for (int yaw = -180; yaw < 180; yaw += 5) {
                    var offset = Vec3.directionFromRotation(10,yaw).scale(6);
                    var half = new Vec3(.45,.7,.45);
                    double distance = frame.退距(axes,offset,half);
                    for (int i = 0; i < 8; i++) {
                        var point = offset.add(half.multiply((i&1)==0?1:-1,(i&2)==0?1:-1,(i&4)==0?1:-1));
                        double depth = point.dot(axes.前()) + distance;
                        assertTrue(Math.abs(point.dot(axes.右())) <= depth * frame.横斜率() + 1e-6);
                        assertTrue(Math.abs(point.dot(axes.上())) <= depth * frame.纵斜率() + 1e-6);
                    }
                }
            }
        }
    }
}
