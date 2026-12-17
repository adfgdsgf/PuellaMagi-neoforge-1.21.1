package com.v2t.puellamagi.client.gui.component;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PowerSelectorTest {
    @Test public void 全部可配置档数都可点中且无空隙() {
        int x = 330, width = 32;
        for (int count = 1; count <= 12; count++) {
            var strip = new 技能面板操作栏.投入条(x, width, count);
            assertEquals(0, strip.命中(x - 1));
            assertEquals(0, strip.命中(x + width));
            for (int i = 1; i <= count; i++) assertEquals(i, strip.命中(strip.中心(i)));
            assertEquals(1, strip.命中(x));
            assertEquals(count, strip.命中(x + width - 1));
            for (int px = x; px < x + width; px++) {
                int nearest = Integer.MAX_VALUE;
                for (int i = 1; i <= count; i++) nearest = Math.min(nearest, Math.abs(strip.中心(i) - px));
                assertEquals(nearest, Math.abs(strip.中心(strip.命中(px)) - px));
            }
        }
    }
}
