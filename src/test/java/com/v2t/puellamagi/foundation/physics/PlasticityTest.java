package com.v2t.puellamagi.foundation.physics;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlasticityTest {
    private final 受拉材料.截面 section = new 受拉材料.截面(new 受拉材料(2,.5,.5),1);
    private final 拉伸曲线 curve = section.曲线(4);
    private static final double EPS=1e-9;

    @Test public void 低载弹性屈服延展卸载松弛再次同载不增长() {
        assertEquals(0,curve.拉伸(4,5,0).永久应变(),0);
        var stretch = curve.拉伸(4,6.5,0);
        assertEquals(.25,stretch.永久应变(),EPS);
        assertEquals(1.5,stretch.弹性伸长(),EPS);
        assertEquals(0,curve.储能(4,5,.25),0);
        assertEquals(1.125,curve.储能(4,6.5,.25),EPS);
        assertEquals(stretch,curve.拉伸(4,6.5,.25));
        assertEquals(.25,curve.受力(1.5,0),EPS);
        assertEquals(1,section.断裂应变(4),EPS);
    }

    @Test public void 加载曲线的面积等于可回收能量加永久变形功() {
        assertEquals(5,curve.剩余功(4,0,0),EPS);
        var hit = curve.吸收(4,0,0,2.375);
        assertEquals(.25,hit.永久应变(),EPS);
        assertEquals(1.25,hit.塑性功(),EPS);
        assertEquals(2.375,curve.储能(4,6.5,0)+hit.塑性功(),EPS);
        assertEquals(5-hit.塑性功(),curve.剩余功(4,0,hit.永久应变()),EPS);
        assertEquals(0,curve.吸收(4,0,hit.永久应变(),1).塑性功(),EPS);
        assertEquals(0,curve.剩余功(4,2,.5),EPS);
    }

    @Test public void 同用量的强线和延展线不等价() {
        var strong = new 受拉材料.截面(new 受拉材料(10,.8,.1),1);
        var ductile = new 受拉材料.截面(new 受拉材料(1,.8,1),1);
        assertFalse(strong.断裂(2));
        assertTrue(ductile.断裂(2));
        assertEquals(0,strong.曲线(20).拉伸(1,1.3,0).永久应变(),0);
        assertTrue(ductile.曲线(20).拉伸(1,1.3,0).永久应变()>0);
        assertTrue(ductile.断裂应变(20)>strong.断裂应变(20));
    }
}
