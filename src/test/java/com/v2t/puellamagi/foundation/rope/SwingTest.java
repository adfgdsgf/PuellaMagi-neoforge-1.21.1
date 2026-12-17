package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class SwingTest {
    private static final Vec3 RIGHT = new Vec3(-1,0,0);
    private static final Vec3 END = new Vec3(0,0,4);
    private static final double EPS = 1e-8;
    private static final 受载路径 straight = 受载路径.空载(Vec3.ZERO,END,List.of());

    @Test public void 镜头固定时向右甩一整圈始终产生同向转矩() {
        for (int degree=0;degree<360;degree++) {
            double angle = Math.toRadians(degree);
            var radius = new Vec3(-Math.sin(angle),0,Math.cos(angle));
            var path = 受载路径.空载(Vec3.ZERO,radius,List.of());
            var drive = 绳摆.环向输入(path,1,0,RIGHT);
            assertEquals(-1,radius.cross(drive).y,EPS);
            assertEquals(0,radius.dot(drive),EPS);
            assertEquals(1,绳摆.环向输入(path,0,1,RIGHT).y,EPS);
        }
    }

    @Test public void 外置支点在目标后方时起摆仍与鼠标同向() {
        var outside = 受载路径.空载(END,Vec3.ZERO,List.of());
        double sign = 绳摆.起摆朝向(outside,RIGHT);
        assertEquals(1,绳摆.环向输入(outside,sign,0,RIGHT).dot(RIGHT),EPS);
        assertEquals(-1,绳摆.环向输入(straight,sign,0,RIGHT).dot(RIGHT),EPS);
    }

    @Test public void 主动驱动不暗中收线且反甩会刹车() {
        var v = RIGHT.scale(.5);
        assertEquals(0,绳摆.切向驱动(straight,END,.35).length(),EPS);
        var stop = 绳摆.求解(straight,4,v,1,v.reverse(),2);
        assertEquals(0,v.add(stop.切向增速()).length(),EPS);
        assertEquals(0,stop.径向修正(),EPS);
        var swing = 绳摆.求解(straight,4,Vec3.ZERO,1,v,2);
        assertEquals(4,END.add(swing.切向增速()).add(0,0,-swing.径向修正()).length(),EPS);
    }

    @Test public void 有余量不提供向心力且绕点缩短有效摆长() {
        var one = 绳摆.求解(straight,4,RIGHT,1,Vec3.ZERO,2);
        var slack = 绳摆.求解(straight,5,RIGHT,1,Vec3.ZERO,2);
        var shortArm = 受载路径.空载(Vec3.ZERO,END,List.of(END.scale(.5)));
        var two = 绳摆.求解(shortArm,4,RIGHT,1,Vec3.ZERO,2);
        assertEquals(0,slack.向心负荷(),EPS);
        assertEquals(2*one.向心负荷(),two.向心负荷(),EPS);
        assertEquals(0,one.切向增速().length(),EPS);
    }

    @Test public void 相同线长下速度平方和质量决定向心负荷并触发断裂() {
        var fast = 绳摆.求解(straight,4,RIGHT.scale(2),1,Vec3.ZERO,2);
        var heavy = 绳摆.求解(straight,4,RIGHT,.5,Vec3.ZERO,2);
        assertEquals(1,fast.向心负荷(),EPS);
        assertEquals(.5,heavy.向心负荷(),EPS);
        var a = new 张力.端(Vec3.ZERO,Vec3.ZERO,0);
        var b = new 张力.端(END,RIGHT.scale(2),1);
        var material = new 受拉材料(.8,1);
        var weak = new 张力(.84,.72,new 受拉材料.截面(material,1));
        var strong = new 张力(.84,.72,new 受拉材料.截面(material,2));
        assertTrue(weak.求解(a,b,List.of(),4,List.of(),0,fast).断裂());
        assertFalse(strong.求解(a,b,List.of(),4,List.of(),0,fast).断裂());
    }
}
