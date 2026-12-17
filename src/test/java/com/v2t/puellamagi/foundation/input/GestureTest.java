package com.v2t.puellamagi.foundation.input;

import com.v2t.puellamagi.core.network.packets.c2s.划动请求包;
import com.v2t.puellamagi.core.network.packets.c2s.技能交互请求包;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;

import static org.junit.Assert.*;

public class GestureTest {
    @Test public void 等速移动不随渲染帧率改变() {
        for (int fps : new int[]{20, 60, 120, 240}) {
            var axis = new 拖动轴(0, 180);
            for (int i = 0; i < fps / 20; i++) axis.采样(new 指向移动(30, 90.0 / fps, 1.0 / fps));
            assertEquals(.5f, axis.取速度(.05), 1e-6);
            assertEquals(0, axis.取速度(.05), 0);
        }
    }

    @Test public void 小幅抖动不启动方向可反转且有上限() {
        var axis = new 拖动轴(1.5, 180);
        for (int i = 0; i < 5; i++) {
            axis.采样(new 指向移动(3, i % 2 == 0 ? 1 : -1, .05));
            assertEquals(0, axis.取速度(.05), 0);
        }
        axis.采样(new 指向移动(0, 60, .05));
        assertEquals(1, axis.取速度(.05), 0);
        axis.采样(new 指向移动(0, -2.25, .05));
        assertEquals(-.25, axis.取速度(.05), 1e-6);
        axis.采样(new 指向移动(0, Double.NaN, .05));
        assertEquals(0, axis.取速度(.05), 0);
    }

    @Test public void 划过正负一百八十度与停笔分段() {
        var pen = new 划动识别(5, 6, .08);
        assertTrue(pen.采样(-175, 2, new 指向移动(10, 0, .02)).isEmpty());
        assertTrue(pen.采样(-175, 2, new 指向移动(0, 0, .04)).isEmpty());
        var stroke = pen.采样(-175, 2, new 指向移动(0, 0, .04)).orElseThrow();
        assertEquals(10, stroke.幅度(), .001);
        assertTrue(stroke.中心方向().z < -.99);
        assertTrue(pen.结束().isEmpty());
        pen.采样(5, 2, new 指向移动(2, 0, .02));
        assertTrue(pen.结束().isEmpty());
        pen.采样(5, 22, new 指向移动(0, 20, .02));
        assertEquals(20, pen.结束().orElseThrow().幅度(), 0);
        assertFalse(new 划动(0, 1, Float.NaN, 0).有效());
    }

    @Test public void 手势包与原有点按滚轮连续解码() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var id = ResourceLocation.withDefaultNamespace("test");
            var stroke = new 划动请求包(id, new 划动(1, 2, 3, 4));
            var drag = 技能交互请求包.拖动(id, -.7f);
            var click = new 技能交互请求包(id, 技能交互.使用);
            var scroll = new 技能交互请求包(id, 技能交互.下滚);
            stroke.encode(buf);
            drag.encode(buf);
            click.encode(buf);
            scroll.encode(buf);
            assertEquals(stroke, 划动请求包.decode(buf));
            assertEquals(drag, 技能交互请求包.decode(buf));
            assertEquals(click, 技能交互请求包.decode(buf));
            assertEquals(scroll, 技能交互请求包.decode(buf));
            assertFalse(buf.isReadable());
        } finally { buf.release(); }
    }
}
