package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.network.packets.c2s.环绕方案包;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class WrapPatternTest {
    private static 环绕图.定位 point(double u) { return 环绕图.定位.取(u,.5); }
    private static final 环绕图.笔画 loop=new 环绕图.笔画(List.of(point(0),point(.25),point(.5),point(.75),point(1)));

    @Test public void 跨缝按短弧跟随身体朝向() {
        var part=new 环绕图.笔画(List.of(point(.875),point(.125)));
        assertEquals(Math.PI/2,part.长度(1,2),1e-8);
        var points=part.展开(Vec3.ZERO,1,2,Math.PI/2);
        assertEquals(0,points.get(points.size()/2).distanceTo(new Vec3(-1,1,0)),1e-8);
    }

    @Test public void 分笔前后总用量不变() {
        var a=new 环绕图.笔画(loop.点().subList(0,3));
        var b=new 环绕图.笔画(loop.点().subList(2,5));
        assertEquals(loop.长度(.5,2),new 环绕图(List.of(a,b)).总长(.5,2),1e-9);
    }

    @Test public void 大量重叠线可以保存且往返不去重() {
        var pattern=new 环绕图(Collections.nCopies(160,loop));
        var plans=new 环绕方案(1,List.of(环绕图.空,pattern,环绕图.空));
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            new 环绕方案包(plans).encode(buf);
            assertEquals(plans,环绕方案包.decode(buf).方案());
            assertEquals(160*Math.PI,pattern.总长(.5,1.8),1e-6);
        } finally { buf.release(); }
    }

    @Test public void 数据边界按实际载荷校验() {
        assertThrows(IllegalArgumentException.class,()->环绕图.解码(new int[]{Integer.MAX_VALUE,1,2}));
        assertThrows(IllegalArgumentException.class,()->环绕图.解码(new int[]{2,-1,2}));
        assertThrows(IllegalArgumentException.class,()->环绕图.解码(new int[]{2,1,1}));
    }

    @Test public void 替换方案时只扣其他技能占用() {
        var budget=布线余量.计算(100,40,16,8,4);
        assertEquals(36,budget.可用(),0);
        assertEquals(48,budget.上限(),0);
        assertEquals(布线余量.状况.可布设,budget.判定(36));
        assertEquals(布线余量.状况.暂占,budget.判定(36.01));
        assertEquals(布线余量.状况.超限,budget.判定(48.01));
    }

    @Test public void 独立连线断开一根保留其它编号和锚点() {
        var anchor=new com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点(
                net.minecraft.core.BlockPos.ZERO,Vec3.ZERO,new Vec3(0,1,0));
        var a=new 连线(1,java.util.Optional.of(anchor),anchor,4);
        var b=new 连线(2,java.util.Optional.empty(),anchor,5);
        var state=丝线.准备(1).更新(a).更新(b);
        assertTrue(state.手持());
        assertEquals(List.of(b),state.松开(java.util.Set.of(1)).连接());
        assertEquals(List.of(a),state.松开(java.util.Set.of(2)).连接());
        assertEquals(2,state.连接().size());
    }
}
