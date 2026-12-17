package com.v2t.puellamagi.client.heartseed;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class ThreadBreakTest {
    private final Vec3 a = Vec3.ZERO;
    private final Vec3 b = new Vec3(1, 0, 0);
    private final Vec3 c = new Vec3(1, 0, 2);
    private final Vec3 d = new Vec3(5, 0, 2);

    @Test public void 受压处断裂且回缩不抄近路() {
        var path = 断丝轨迹.切开(a, d, List.of(b, c), 2.0);
        var cut = b.lerp(c, .5);
        assertEquals(List.of(a, b, cut), path.片段(false, 1));
        assertEquals(List.of(d, c, cut), path.片段(true, 1));
        assertEquals(List.of(a, b), path.片段(false, .5));
        assertEquals(List.of(d, new Vec3(2.5, 0, 2)), path.片段(true, .5));
        assertEquals(List.of(d), path.片段(true, 0));
    }

    @Test public void 轴向过载从折线弧长中点断开() {
        var path = 断丝轨迹.切开(a, d, List.of(b, c), -1);
        assertEquals(new Vec3(1.5, 0, 2), path.片段(false, 1).getLast());
        assertEquals(path.片段(false, 1).getLast(), path.片段(true, 1).getLast());
    }
}
