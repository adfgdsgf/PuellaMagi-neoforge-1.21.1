package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.张力;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.rope.横向接触;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;
import static org.junit.Assert.*;

public class ThreadMaterialTest {
    @Test public void 截面分摊负荷韧性改变上限() {
        var single = new 线材(1, 1).截面(1, .5, 1);
        var pair = new 线材(2, 1).截面(1, .5, 1);
        var tough = new 线材(1, 1).截面(1, .5, 1.2);
        assertEquals(1.1, single.相对负荷(1.1), 1e-8);
        assertEquals(.55, pair.相对负荷(1.1), 1e-8);
        assertEquals(1.1, tough.相对负荷(1.1), 1e-8);
        assertTrue(single.断裂(1));
        assertFalse(pair.断裂(1.1));
        assertFalse(tough.断裂(1.1));
        assertTrue(tough.断裂(1.2));
    }

    @Test public void 强化保留细线截面并与并股分别计费() {
        var infused = new 线材(1, 3);
        var pair = new 线材(2, 1);
        assertEquals(3, infused.用量());
        assertEquals(2, pair.用量());
        assertEquals(6, new 线材(2, 3).用量());
        assertEquals(1, infused.截面(.8, .5, 1).面积(), 0);
        assertEquals(pair.截面(.8, .5, 1).极限拉力(), infused.截面(.8, .5, 1).极限拉力(), 1e-8);
    }

    @Test public void 同样拉长一格短线更紧且同样应变产生同样的静态张力() {
        var a = new 张力.端(Vec3.ZERO, Vec3.ZERO, 0);
        var b = new 张力.端(new Vec3(5, 0, 0), Vec3.ZERO, 0);
        var c = new 张力.端(new Vec3(9, 0, 0), Vec3.ZERO, 0);
        var d = new 张力.端(new Vec3(10, 0, 0), Vec3.ZERO, 0);
        var line = new 张力(1, .8, new 线材(1, 1).截面(1, .5, 1));
        double slow = line.求解(a, b, List.of(), 4).拉力();
        assertEquals(slow / 2, line.求解(a, c, List.of(), 8).拉力(), 1e-8);
        assertEquals(slow, line.求解(a, d, List.of(), 8).拉力(), 1e-8);
        assertTrue(line.求解(a, b, List.of(), 4, List.of(), .2).拉力() > slow);
    }

    @Test public void 同一伸长受到快速冲击时可超过限速并绷断() {
        var a = new 张力.端(Vec3.ZERO, Vec3.ZERO, 0);
        var end = new Vec3(5, 0, 0);
        var line = new 张力(1, .2, new 线材(1, 1).截面(1, .5, 1));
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
}
