package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.foundation.client.ui.界面外观;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;
import static org.junit.Assert.*;

public class GlassBarTest {
    private final 斜端进度条 bar = new 斜端进度条(
            new 界面外观.图块(ResourceLocation.parse("test:rail"), 200, 32, 0, 0, 200, 32, 42),
            8, 24, 38, 23);

    @Test public void 满条的四个角贴合内壁且左右对称() {
        var shape = bar.计算轮廓(0, 0, 200, 32, 1);
        assertEquals(38, shape.上起点(), 0);
        assertEquals(23, shape.下起点(), 0);
        assertEquals(162, shape.上起点() + shape.上长(), 0);
        assertEquals(177, shape.下起点() + shape.下长(), 0);
        assertEquals(8, shape.顶边(), 0);
        assertEquals(16, shape.高(), 0);
    }

    @Test public void 不同尺寸下斜面无交叉且面积与读数相符() {
        for (int height : new int[]{5, 8, 11, 16}) {
            var full = bar.计算轮廓(48, 8, 86, height, 1);
            for (int i = 0; i <= 100; i++) {
                float ratio = i / 100f;
                var s = bar.计算轮廓(48, 8, 86, height, ratio);
                assertTrue(s.上长() >= 0 && s.上长() <= full.上长());
                assertTrue(s.下长() >= 0 && s.下长() <= full.下长());
                assertEquals(ratio, (s.上长() + s.下长()) / (full.上长() + full.下长()), .00001);
            }
        }
    }
}
