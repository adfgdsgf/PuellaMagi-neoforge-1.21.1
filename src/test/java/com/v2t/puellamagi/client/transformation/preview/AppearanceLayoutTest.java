package com.v2t.puellamagi.client.transformation.preview;

import org.junit.Test;

import static org.junit.Assert.*;

public class AppearanceLayoutTest {
    @Test public void 三个默认外观占满单行() {
        var layout = 外观布局.fit(640, 360, 3);
        assertEquals(3, layout.columns());
        assertEquals(1, layout.rows());
        assertEquals(3, layout.capacity());
        assertTrue(layout.cell(0).height() > 180);
        assertFalse(layout.overPreview(layout.listLeft(), layout.gridTop()));
    }

    @Test public void 缩放和目录变化后卡片保持在内容区内() {
        for (int width : new int[]{320, 427, 640, 1280}) {
            for (int height : new int[]{240, 360, 720}) {
                for (int count : new int[]{0, 3, 5, 11, 120}) {
                    var layout = 外观布局.fit(width, height, count);
                    assertTrue(layout.left() >= 11 && layout.top() >= 9);
                    assertTrue(layout.bottom() + 69 <= height);
                    assertTrue(layout.capacity() > 0);
                    for (int i = 0; i < layout.capacity(); i++) {
                        var cell = layout.cell(i);
                        assertTrue(cell.x() >= layout.listLeft() && cell.y() >= layout.gridTop());
                        assertTrue(cell.width() >= 53 && cell.height() >= 69);
                        assertTrue(cell.x() + cell.width() <= layout.listLeft() + layout.gridWidth());
                        assertTrue(cell.y() + cell.height() <= layout.bottom());
                    }
                }
            }
        }
    }
}
