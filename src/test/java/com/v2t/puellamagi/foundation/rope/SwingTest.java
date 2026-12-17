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

    @Test public void 传力按线长推进且连续反甩不会覆盖上一股力() {
        var shortLine = new 沿线传递<Vec3>();
        var longLine = new 沿线传递<Vec3>();
        for (var line : List.of(shortLine,longLine)) line.送入(RIGHT);
        shortLine.推进(4,1,.04);
        longLine.推进(12,1,.04);
        assertEquals(RIGHT,shortLine.取出());
        assertNull(longLine.取出());
        longLine.送入(RIGHT.reverse());
        longLine.推进(12,1,.04);
        assertNull(longLine.取出());
        longLine.推进(12,1,.04);
        assertEquals(RIGHT,longLine.取出());
        assertNull(longLine.取出());
        longLine.推进(12,1,.04);
        assertEquals(RIGHT.reverse(),longLine.取出());
        assertFalse(longLine.有信号());
    }

    @Test public void 响应只克服操作轴的惯性且不额外加速同向移动() {
        var current = RIGHT.scale(-1).add(0,.7,0);
        var force = RIGHT.scale(.2);
        for (double ratio : new double[]{0,.5,1}) {
            var drive = 绳摆.随手施力(force,.1,4,current,1,ratio);
            assertEquals(.2 + ratio,drive.dot(RIGHT),EPS);
            assertEquals(0,drive.y,EPS);
            assertEquals(0,绳摆.随手施力(force,.1,4,RIGHT,1,ratio).length(),EPS);
        }
        var line = new 沿线传递<Vec3>();
        line.送入(force);
        line.推进(0,.84,.04);
        assertEquals(force,line.取出());
    }

    @Test public void 伸缩积累在途进度换线清空() {
        var line = new 沿线传递<Vec3>();
        line.送入(RIGHT);
        line.推进(20,1,.04);
        assertNull(line.取出());
        line.推进(6,1,.04);
        assertEquals(RIGHT,line.取出());
        line.送入(RIGHT);
        line.清空();
        line.推进(2,1,.04);
        assertNull(line.取出());
    }

    @Test public void 长线转动惯量使相同反向冲量更难刹停() {
        var far = 受载路径.空载(Vec3.ZERO,END.scale(3),List.of());
        var brake = RIGHT.scale(-.5);
        var near = 绳摆.求解(straight,4,RIGHT,1,brake,2,.04);
        var distant = 绳摆.求解(far,12,RIGHT,1,brake,2,.04);
        assertTrue(near.切向增速().length() > distant.切向增速().length());
        assertTrue(RIGHT.add(distant.切向增速()).dot(RIGHT) > 0);
        assertEquals(0,绳摆.求解(far,12,RIGHT,1,Vec3.ZERO,2,.04).切向增速().length(),EPS);
    }

    @Test public void 跟手只沿手势补力不主动消除同向惯性() {
        var fast = RIGHT.scale(2);
        var force = RIGHT.scale(.4);
        assertEquals(0,绳摆.随手施力(force,.1,4,fast,1).length(),EPS);
        assertEquals(.4,绳摆.随手施力(force.reverse(),.1,4,fast,1).length(),EPS);
        assertEquals(4*Math.sin(.05),绳摆.随手施力(force,.05,4,Vec3.ZERO,1).length(),EPS);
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
