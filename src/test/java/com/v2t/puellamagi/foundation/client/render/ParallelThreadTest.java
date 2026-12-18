package com.v2t.puellamagi.foundation.client.render;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class ParallelThreadTest {
    @Test public void 线身对称排列且不超出可选范围() {
        for (int count : List.of(1,2,3,4,32)) {
            var bundle = new 并行线束(count,.06,.15);
            for (int i = 0; i < count; i++) {
                assertEquals(-bundle.偏移(i),bundle.偏移(count-1-i),1e-9);
                assertTrue(Math.abs(bundle.偏移(i)) <= .15 + 1e-9);
                if (i > 0) assertTrue(bundle.偏移(i) > bundle.偏移(i-1));
            }
        }
    }

    @Test public void 移动时保留接触点且正对视线时平滑合拢() {
        var bundle = new 并行线束(3,.06,.15);
        var start = Vec3.ZERO;
        var bend = new Vec3(0,0,3);
        var end = new Vec3(4,0,3);
        var pivots = List.of(bend);
        for (double x : List.of(-1.,-.001,0.,.001,1.)) {
            var view = new Vec3(x,0,-1);
            var path = bundle.分线(0,view,start,pivots,end);
            assertTrue(path.contains(bend));
            assertSame(pivots,bundle.分线(1,view,start,pivots,end));
            for (var v : path) {
                assertTrue(Math.abs(v.y) <= .06 + 1e-9);
                if (v.z < 3 && Math.abs(x) <= .001) assertEquals(0,v.y,.001);
            }
        }
    }
}
