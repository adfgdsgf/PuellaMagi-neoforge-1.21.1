package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.foundation.input.划动;
import com.v2t.puellamagi.foundation.geometry.切割带;
import com.v2t.puellamagi.foundation.geometry.区间;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class CutGeometryTest {
    private final 切割带 blade = new 切割带(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, 0, 1), .2, .1);
    private final 区间 span = new 区间(-5, 5);

    @Test public void 只要横向重叠但前后或高度错开就不命中() {
        var target = AABB.ofSize(Vec3.ZERO, 1, 2, 1);
        assertTrue(blade.扫过(target.move(0, 3, 0), span).isEmpty());
        assertTrue(blade.扫过(target.move(0, 0, 2), span).isEmpty());
        assertEquals(new 区间(-.5, .5), blade.扫过(target, span).orElseThrow());
    }

    @Test public void 斜向包围盒角落与刀面分离() {
        var slanted = new 切割带(Vec3.ZERO, new Vec3(1, 1, 0), new Vec3(0, 0, 1), .1, .1);
        var miss = AABB.ofSize(new Vec3(2, -2, 0), .5, .5, .5);
        assertTrue(slanted.包围盒(span).intersects(miss));
        assertTrue(slanted.扫过(miss, span).isEmpty());
        assertTrue(slanted.扫过(miss.move(0, 4, 0), span).isPresent());
    }

    @Test public void 障碍间空洞不会重新合并() {
        var visible = new 波有效区间();
        visible.遮挡(new 区间(-.25, .25));
        visible.遮挡(new 区间(-.4, .25));
        assertEquals(List.of(new 区间(-1, -.4), new 区间(.25, 1)), visible.有效段());
        assertFalse(visible.可见(new 区间(-.1, .1)));
        visible.遮挡(span);
        assertTrue(visible.是否全空());
    }

    @Test public void 大角度挥动有界且朝上时横轴不退化() {
        var wave = 斩击体积.创建(Vec3.ZERO, new 划动(-90, 90, 90, 90), 90, .5, .5);
        assertEquals(10, wave.截面(10).半宽(), .001);
        assertEquals(0, wave.延展().dot(wave.前进()), .001);
        assertEquals(1, wave.延展().length(), .001);
    }
}
