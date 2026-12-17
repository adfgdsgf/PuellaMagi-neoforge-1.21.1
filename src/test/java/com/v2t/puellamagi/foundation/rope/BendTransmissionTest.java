package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class BendTransmissionTest {
    private static final Vec3 X = new Vec3(1,0,0), Y = new Vec3(0,1,0), Z = new Vec3(0,0,1);
    private static final double EPS = 1e-10;

    private static double 行程(受载路径 path, Vec3 direction) {
        return 绕线传动.有效行程(path,direction,.35);
    }

    @Test public void 直线和拆墙后没有额外损耗() {
        var direct = 受载路径.空载(X.reverse(),X,List.of());
        var split = 受载路径.空载(X.reverse(),X,List.of(Vec3.ZERO));
        assertEquals(.6,行程(direct,Z.scale(.6)),EPS);
        assertEquals(.6,行程(split,Z.scale(-.6)),EPS);
        assertEquals(0,行程(split,Vec3.ZERO),EPS);
    }

    @Test public void 同速卸载比压入容易且与端点顺序无关() {
        var bend = 受载路径.空载(X.reverse(),Z,List.of(Vec3.ZERO));
        var backwards = 受载路径.空载(Z,X.reverse(),List.of(Vec3.ZERO));
        double free = 行程(bend,X);
        double tangent = 行程(bend,Y);
        double press = 行程(bend,X.reverse());
        assertTrue(1 >= free && free > tangent && tangent > press && press > 0);
        assertEquals(free,行程(backwards,X),EPS);
        assertEquals(1,绕线传动.有效行程(bend,X,0),EPS);
        assertEquals(.5 * press,行程(bend,X.scale(-.5)),EPS);
    }

    @Test public void 镜像和竖直绕行按实际接触方向响应() {
        var above = 受载路径.空载(X.reverse(),X,List.of(Y));
        var below = 受载路径.空载(X.reverse(),X,List.of(Y.reverse()));
        assertTrue(行程(above,Y) > 行程(above,Y.reverse()));
        assertEquals(行程(above,Y),行程(below,Y.reverse()),EPS);
        assertEquals(行程(above,Y.reverse()),行程(below,Y),EPS);
    }

    @Test public void 反向弯折仍逐段消耗行程且直段细分不改变结果() {
        var first = 受载路径.空载(X.reverse(),Z,List.of(Vec3.ZERO));
        var second = 受载路径.空载(Vec3.ZERO,Z.add(X),List.of(Z));
        var both = 受载路径.空载(X.reverse(),Z.add(X),List.of(Vec3.ZERO,Z));
        var split = 受载路径.空载(X.reverse(),Z.add(X),List.of(Vec3.ZERO,Z.scale(.5),Z));
        assertEquals(行程(first,X)*行程(second,X),行程(both,X),EPS);
        assertEquals(行程(both,X),行程(both,X.reverse()),EPS);
        assertTrue(行程(both,X) < 行程(first,X));
        assertEquals(行程(both,X),行程(split,X),EPS);
    }
}
