package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.张力;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.rope.横向接触;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;
import java.util.Optional;
import com.v2t.puellamagi.foundation.rope.断裂运动;
import com.v2t.puellamagi.foundation.rope.线体分割;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import net.minecraft.core.BlockPos;
import static com.v2t.puellamagi.system.heartseed.weave.ThreadFixtures.线;
import static org.junit.Assert.*;

public class ThreadMaterialTest {
    private static final 方块锚点 A = new 方块锚点(BlockPos.ZERO,Vec3.ZERO,new Vec3(0,1,0));
    private static final 方块锚点 B = new 方块锚点(BlockPos.ZERO.above(),new Vec3(0,1,0),new Vec3(0,1,0));

    @Test public void 魔力改变下一根线且不改变旧线的强度储能和计费() {
        var first = new 连线(1,Optional.of(A),B,7,线(1,1));
        var state = 丝线.准备(1).更新(first).调整投入(4);
        assertSame(first,state.当前().orElseThrow());
        assertEquals(2,state.用量(4),0);
        assertEquals(1,丝线.准备(1).调整投入(4).用量(4),0);
        var second = new 连线(2,Optional.empty(),A,3,线(1,4));
        var mixed = state.更新(second);
        assertEquals(6,mixed.用量(4),0);
        var swapped = mixed.更新(new 连线(1,first.线根(),B,3,first.材料()))
                .更新(new 连线(2,second.线根(),A,7,second.材料()));
        assertEquals(9,swapped.用量(4),0);
        assertEquals(first.材料().物性().储能(3,5),second.材料().物性().储能(3,5),0);
        assertTrue(first.材料().物性().截面().极限拉力() < second.材料().物性().截面().极限拉力());
        assertEquals(2,mixed.停操().开始(1).用量(4),0);
    }

    @Test public void 操纵与断开后残段保留原线魔力() {
        var line = new 连线(1,Optional.empty(),A,7,线(2,3));
        var moved = line.操作(连线.收放方式.滚轮);
        var tail = new 悬丝(线体分割.原端.起点,悬丝.挂点.手持(),List.of(Vec3.ZERO,B.位置()),1,2,0,断裂运动.静止);
        var broken = moved.保留(List.of(tail)).orElseThrow();
        assertSame(line.材料(),broken.材料());
        assertEquals(6,丝线.准备(1).更新(broken).用量(4),0);
    }

    @Test public void 环绕按相同物性的总长取整且残段与原线共同计费() {
        var points = List.of(Vec3.ZERO,B.位置());
        var stroke = new 环绕线组.线(points,1.5);
        var light = new 环绕运用.笔(stroke,线(1,1));
        var strong = new 环绕运用.笔(stroke,线(1,4));
        var tail = new 悬丝(线体分割.原端.起点,stroke.挂点(),points,1,1,0,断裂运动.静止);
        var state = 环绕运用.状态.创建(List.of(light,strong,light),
                List.of(new 环绕运用.残丝(tail,light.材料())),4);
        assertEquals(5,state.用量());
    }

    @Test public void 面板单段报价和延长后的实际占用一致() {
        var sample = 线(2,1);
        var material = new 线材(sample.魔力(),sample.物性(),137*132);
        var state = 丝线.准备(1).更新(new 连线(1,Optional.empty(),A,7,material));
        assertEquals(15,material.单段出力(4));
        assertEquals(30,state.占用(4,4));
        assertEquals(38,state.更新(new 连线(2,Optional.empty(),B,7,线(1,1))).占用(4,4));
    }

    @Test public void 延展改变断裂应变而不改变强度() {
        var single = new 线材.注入(1, 1).截面(1, .5, .8,0);
        var pair = new 线材.注入(2, 1).截面(1, .5, .8,0);
        var tough = new 线材.注入(1, 1).截面(1, .5, .8,.2);
        assertEquals(1.1, single.相对负荷(1.1), 1e-8);
        assertEquals(.55, pair.相对负荷(1.1), 1e-8);
        assertEquals(1.1, tough.相对负荷(1.1), 1e-8);
        assertTrue(single.断裂(1));
        assertFalse(pair.断裂(1.1));
        assertTrue(tough.断裂(1.1));
        assertEquals(1.2,tough.断裂应变(1),1e-9);
    }

    @Test public void 强化保留细线截面并与并股分别计费() {
        var infused = new 线材.注入(1, 3);
        var pair = new 线材.注入(2, 1);
        assertEquals(3, infused.用量());
        assertEquals(2, pair.用量());
        assertEquals(6, new 线材.注入(2, 3).用量());
        assertEquals(1, infused.截面(.8, .5, .8,0).面积(), 0);
        assertEquals(pair.截面(.8, .5, .8,0).极限拉力(), infused.截面(.8, .5, .8,0).极限拉力(), 1e-8);
    }

    @Test public void 同样拉长一格短线更紧且同样应变产生同样的静态张力() {
        var a = new 张力.端(Vec3.ZERO, Vec3.ZERO, 0);
        var b = new 张力.端(new Vec3(5, 0, 0), Vec3.ZERO, 0);
        var c = new 张力.端(new Vec3(9, 0, 0), Vec3.ZERO, 0);
        var d = new 张力.端(new Vec3(10, 0, 0), Vec3.ZERO, 0);
        var line = new 张力(1, .8, new 线材.注入(1, 1).截面(1, .5, .8,0));
        double slow = line.求解(a, b, List.of(), 4).拉力();
        assertEquals(slow / 2, line.求解(a, c, List.of(), 8).拉力(), 1e-8);
        assertEquals(slow, line.求解(a, d, List.of(), 8).拉力(), 1e-8);
        assertTrue(line.求解(a, b, List.of(), 4, List.of(), .2).拉力() > slow);
    }

    @Test public void 同一伸长受到快速冲击时可超过限速并绷断() {
        var a = new 张力.端(Vec3.ZERO, Vec3.ZERO, 0);
        var end = new Vec3(5, 0, 0);
        var line = new 张力(1, .2, new 线材.注入(1, 1).截面(1, .5, .8,0));
        assertFalse(line.求解(a, new 张力.端(end, Vec3.ZERO, 0), List.of(), 4).断裂());
        var hit = line.求解(a, new 张力.端(end, new Vec3(2, 0, 0), 1), List.of(), 4);
        assertEquals(1.25, hit.拉力(), 1e-8);
        assertTrue(hit.断裂());
        assertEquals(Vec3.ZERO, hit.终点增速());
        // 两侧各 2.5 格，入射和出射各倾斜 30 度，线长梯度为 1。
        var in = new Vec3(Math.sqrt(.75),0,.5);
        var out = new Vec3(in.x,0,-.5);
        var point = new 受载路径.受力点(new 横向接触(0,1,false),in.subtract(out),1,2.5,1,1,in,out);
        var pin = new 张力.端(in.add(out).scale(2.5),Vec3.ZERO,0);
        var side = line.求解(a,pin,List.of(in.scale(2.5)),4,
                List.of(point.侧压(new Vec3(0,0,2),1)),0);
        assertEquals(hit.拉力(), side.拉力(), 0);
        assertTrue(side.断裂());
        assertTrue(side.侧向增速().isEmpty());
    }

    @Test public void 永久延展同步后与收放长度分开且保留到下一次收线() {
        var snap=new 丝线快照(Optional.of(Vec3.ZERO),Optional.of(B.位置()),0,List.of(),4,4,1,0).延展(.25);
        var buffer=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            丝线快照.CODEC.encode(buffer,snap);
            var restored=丝线快照.CODEC.decode(buffer);
            assertEquals(snap,restored);
            assertEquals(4,restored.工作长度(1,4),0);
            assertEquals(5,restored.松弛长度(1,4),0);
            assertEquals(2.5,restored.定长(2,2).松弛长度(3,2),0);
        } finally { buffer.release(); }
    }
}
