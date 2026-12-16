package com.v2t.puellamagi.system.adaptation;

import org.junit.Test;
import static org.junit.Assert.*;

public class AdaptationConfigRuleTest {
    @Test
    public void 等级时长按秒递增() {
        assertEquals(300L, 适应时长规则.按现象等级计算tick(1, 15, 5));
        assertEquals(400L, 适应时长规则.按现象等级计算tick(2, 15, 5));
        assertEquals(500L, 适应时长规则.按现象等级计算tick(3, 15, 5));
    }

    @Test
    public void 燃烧时间按比例缩短并在进度满时无效() {
        assertEquals(100, 适应时长规则.计算燃烧时间(100, 0.0D));
        assertEquals(50, 适应时长规则.计算燃烧时间(100, 0.5D));
        assertEquals(0, 适应时长规则.计算燃烧时间(100, 1.0D));
        assertEquals(0, 适应时长规则.计算燃烧时间(100, 2.0D));
    }

    @Test
    public void 火焰伤害频率进度封顶后才完全免疫() {
        assertFalse(适应时长规则.火焰伤害是否免疫(0.99D));
        assertTrue(适应时长规则.火焰伤害是否免疫(1.0D));
        assertTrue(适应时长规则.火焰伤害是否免疫(2.0D));
    }

    @Test
    public void 火焰伤害按实际基准间隔降低频率并按进度减伤() {
        assertEquals(20, 适应时长规则.计算火焰伤害间隔(10, 0.5D));
        assertEquals(1.0D, 适应时长规则.计算火焰伤害倍率(0.0D), 0.0001D);
        assertEquals(0.5D, 适应时长规则.计算火焰伤害倍率(0.5D), 0.0001D);
        assertEquals(0.0D, 适应时长规则.计算火焰伤害倍率(1.0D), 0.0001D);
    }

    @Test
    public void 燃烧持续时间进度封顶后清除状态() {
        assertFalse(适应时长规则.燃烧时间是否完全免疫(0.99D));
        assertTrue(适应时长规则.燃烧时间是否完全免疫(1.0D));
    }

    @Test
    public void 首次恢复为零进度后按最高DPS和倍率计算() {
        assertEquals(0.0D, 适应时长规则.计算生命恢复(10.0D, 0.0D, 2.0D), 0.0001D);
        assertEquals(4.0D, 适应时长规则.计算生命恢复(10.0D, 0.2D, 2.0D), 0.0001D);
        assertEquals(20.0D, 适应时长规则.计算生命恢复(10.0D, 1.0D, 2.0D), 0.0001D);
        assertEquals(20.0D, 适应时长规则.计算生命恢复(10.0D, 1.5D, 2.0D), 0.0001D);
    }

    @Test
    public void 生命恢复间隔缩短时基础周期总量不变() {
        long 当前间隔 = 适应时长规则.计算生命恢复间隔tick(0.0D, 20L, 1L);
        double 当前单次量 = 适应时长规则.计算生命恢复单次量(10.0D, 20L, 当前间隔);
        assertEquals(20L, 当前间隔);
        assertEquals(10.0D, 当前单次量, 0.0001D);

        当前间隔 = 适应时长规则.计算生命恢复间隔tick(1.0D, 20L, 1L);
        当前单次量 = 适应时长规则.计算生命恢复单次量(10.0D, 20L, 当前间隔);
        assertEquals(1L, 当前间隔);
        assertEquals(0.5D, 当前单次量, 0.0001D);
        assertEquals(10.0D, 当前单次量 * (20L / 当前间隔), 0.0001D);
    }

    @Test
    public void 生命恢复间隔按进度线性缩短且最低为一tick() {
        assertEquals(20L, 适应时长规则.计算生命恢复间隔tick(0.0D, 20L, 1L));
        assertEquals(11L, 适应时长规则.计算生命恢复间隔tick(0.5D, 20L, 1L));
        assertEquals(1L, 适应时长规则.计算生命恢复间隔tick(1.0D, 20L, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> 适应时长规则.计算生命恢复间隔tick(1.0D, 20L, 0L));
    }
}
