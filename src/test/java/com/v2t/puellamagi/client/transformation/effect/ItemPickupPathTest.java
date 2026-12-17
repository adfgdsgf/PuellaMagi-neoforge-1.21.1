package com.v2t.puellamagi.client.transformation.effect;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ItemPickupPathTest {
    @Test public void 先出丝再绕线最后拉回且距离来自实际起点() {
        Vec3 receiver = new Vec3(0, 1, 0);
        int previous = 0;
        for (double distance : new double[]{0, 1, 10, 64, 200, 800}) {
            var start = receiver.add(distance, 0, 0);
            var path = 拾取轨迹.from(start, receiver);
            assertTrue(path.ticks() > previous);
            previous = path.ticks();
            assertEquals(receiver, path.sample(0, receiver).tip());
            var winding = path.sample(path.ticks() * .27f, receiver);
            assertEquals(start, winding.item());
            assertEquals(start, winding.tip());
            assertTrue(winding.wound() > 0 && winding.wound() < 1);
            double last = distance;
            for (int tick = 0; tick <= path.ticks(); tick++) {
                var frame = path.sample(tick, receiver);
                assertTrue(frame.item().x <= last && frame.item().x >= 0);
                assertTrue(Double.isFinite(frame.item().y));
                if (frame.tension() > 0) assertEquals(1, frame.wound(), .0001);
                last = frame.item().x;
            }
            assertEquals(0, last, .0001);
        }
    }

    @Test public void 已缠好的物品从线头直接收回() {
        var start = new Vec3(1, 2, 3);
        var path = 拾取轨迹.from(start, Vec3.ZERO);
        var first = path.收尾(0, Vec3.ZERO);
        assertEquals(start, first.tip());
        assertEquals(1, first.wound(), 0);
        assertTrue(path.收尾刻数() < path.ticks());
        assertEquals(Vec3.ZERO, path.收尾(path.收尾刻数(), Vec3.ZERO).item());
    }

    @Test public void 长距离回拉在手边先减速再淡出() {
        var path = 拾取轨迹.from(new Vec3(200, 0, 0), Vec3.ZERO);
        var arriving = path.sample(.83f * path.ticks(), Vec3.ZERO);
        assertEquals(1, arriving.scale(), .001);
        assertTrue(arriving.item().x > 0 && arriving.item().x < 2);
    }

    @Test public void 拾取者移动时落点随当前外观更新() {
        var path = 拾取轨迹.from(new Vec3(2, 0, -3), Vec3.ZERO);
        var moved = new Vec3(4, 1, 1);
        var end = path.sample(path.ticks(), moved);
        assertEquals(moved, end.item());
        assertEquals(moved, end.tip());
        assertEquals(0, end.scale(), .0001);
    }
}
