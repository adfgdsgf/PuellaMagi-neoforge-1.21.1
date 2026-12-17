package com.v2t.puellamagi.foundation.input;

import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.core.network.packets.c2s.划动请求包;
import com.v2t.puellamagi.core.network.packets.c2s.技能交互请求包;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;

import static org.junit.Assert.*;

public class GestureTest {
    @Test public void 行走与手势只合成一次且方向相反时能抵消() {
        var step = new Vec3(0,0,-.25);
        var drag = 拖动轴.合并平移(Vec3.ZERO,step,0,2);
        assertEquals(-.125,drag.y,1e-6);
        assertEquals(0,拖动轴.合并平移(drag.reverse(),step,0,2).length(),1e-6);
        assertEquals(1,拖动轴.合并平移(new Vec3(.8,-.6,0),step,0,2).length(),1e-6);
        assertEquals(drag.y,拖动轴.合并平移(Vec3.ZERO,new Vec3(.25,0,0),90,2).y,1e-6);
    }

    @Test public void 甩动按合速度识别且慢瞄不会跨刻累积() {
        for (int fps : new int[]{20,60,120,240}) {
            var axis = new 拖动轴(1.5,180);
            for (int i = 0; i < 20; i++) {
                axis.采样(new 指向移动(1,0,.05));
                assertEquals(0,axis.取甩速(.05).length(),0);
            }
            for (int i = 0; i < fps / 20; i++) axis.采样(new 指向移动(-72.0/fps,96.0/fps,1.0/fps));
            assertEquals(.5f,axis.取甩速(.05).length(),1e-6);
            axis.采样(new 指向移动(0,-6,.05));
            assertEquals(.5f,axis.取甩速(.05).length(),1e-6);
            axis.采样(new 指向移动(-45,0,.05));
            assertEquals(1,axis.取甩速(.05).length(),0);
            assertEquals(0,axis.取甩速(.05).length(),0);
        }
    }

    @Test public void 静止帧不占用甩动时间或改变起手朝向() {
        var held = new 拖动轴(1.5,180);
        var immediate = new 拖动轴(1.5,180);
        var stroke = new 指向移动(16,0,.04);
        held.采样(new 指向移动(0,0,.05),90,30);
        held.采样(stroke,0,0);
        held.采样(new 指向移动(0,0,.02),90,0);
        immediate.采样(stroke,0,0);
        assertEquals(immediate.取甩速(.05),held.取甩速(.05));
    }

    @Test public void 操线响应限制在合法区间() {
        var impulse = new Vec3(.5,0,0);
        for (double response : new double[]{-1,1.01,Double.NaN,Double.POSITIVE_INFINITY})
            assertFalse(new 拖动输入(impulse,.1,response).有效());
        for (double response : new double[]{0,.5,1})
            assertTrue(new 拖动输入(impulse,.1,response).有效());
    }

    @Test public void 环向补力与起手朝向和后续转动无关() {
        for (int yaw : new int[]{0,90,180,-90}) {
            var axis = new 拖动轴(0,180);
            axis.采样(new 指向移动(6,-8,.025),yaw,45);
            axis.采样(new 指向移动(6,-8,.025),yaw+90,-30);
            assertEquals(0,axis.取平面甩速(.05).distanceTo(new Vec3(.6,.8,0)),1e-6);
        }
    }

    @Test public void 左右与俯仰按起手视角映射到世界() {
        var axis = new 拖动轴(0,180);
        axis.采样(new 指向移动(6,0,.025),0,0);
        axis.采样(new 指向移动(6,0,.025),90,0);
        assertEquals(0,axis.取甩速(.05).distanceTo(new Vec3(-1,0,0)),1e-5);
        axis.采样(new 指向移动(12,0,.05),180,0);
        assertEquals(0,axis.取甩速(.05).distanceTo(new Vec3(1,0,0)),1e-5);
        axis.采样(new 指向移动(0,-12,.05),90,0);
        assertEquals(0,axis.取甩速(.05).distanceTo(new Vec3(0,1,0)),1e-5);
    }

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

    @Test public void 镜头完全静止也能从当前位置画出斩击() {
        var pen = new 划动识别(5,6,.08);
        pen.移动(175,0,new 指向移动(10,3,.02));
        pen.移动(175,0,new 指向移动(10,3,.02));
        var stroke = pen.结束().orElseThrow();
        assertEquals(20,stroke.横移(),1e-6);
        assertEquals(6,stroke.纵移(),1e-6);
        pen.移动(175,0,new 指向移动(-8,0,.02));
        assertEquals(-8,pen.结束().orElseThrow().横移(),0);
    }

    @Test public void 甩动与慢瞄共享速度死区() {
        var axis = new 拖动轴(1.5,180);
        assertFalse(axis.超过死区(new 指向移动(.2,0,.02),.05));
        assertTrue(axis.超过死区(new 指向移动(1,0,.02),.05));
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
            var drag = 技能交互请求包.拖动(id, 246, new 拖动输入(new Vec3(-.7, .2, .45),.4,.5));
            var click = new 技能交互请求包(id, 技能交互.使用);
            var scroll = new 技能交互请求包(id, 技能交互.下滚);
            var edit = new 技能交互请求包(id, 技能交互.槽位取消,4,拖动输入.空);
            edit.encode(buf);
            stroke.encode(buf);
            drag.encode(buf);
            click.encode(buf);
            scroll.encode(buf);
            assertEquals(edit, 技能交互请求包.decode(buf));
            assertEquals(stroke, 划动请求包.decode(buf));
            assertEquals(drag, 技能交互请求包.decode(buf));
            assertEquals(click, 技能交互请求包.decode(buf));
            assertEquals(scroll, 技能交互请求包.decode(buf));
            assertFalse(buf.isReadable());
        } finally { buf.release(); }
    }
}
