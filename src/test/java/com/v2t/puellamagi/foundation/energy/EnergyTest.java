package com.v2t.puellamagi.foundation.energy;

import com.mojang.serialization.JsonOps;
import org.junit.Test;
import static org.junit.Assert.*;

public class EnergyTest {
    @Test public void 同一预算反推正推不增能且性质保留原对象() {
        Object nature = new Object();
        var demand = new 能量预算(10,12);
        var profile = 能量掌控.默认.调整通用(50).调整专项("weave",80);
        var normal = profile.效率("flight").试算(nature,demand);
        var weave = profile.效率("weave");
        var sample = weave.试算(nature,demand);
        assertSame(nature,sample.性质());
        assertEquals(new 能量预算(20,24),normal.投入());
        assertEquals(new 能量预算(25,30),sample.投入());
        assertEquals(new 能量预算(15,18),sample.损耗());
        assertEquals(demand,weave.可用(sample.投入()));
        assertTrue(sample.投入().容纳(sample.有效()));
        assertEquals(new 能量预算(0,0),转换效率.无损.试算(nature,demand).损耗());
    }

    @Test public void 两级损耗只在最终分配时向上取整() {
        for (int i = 1; i <= 100; i++) {
            var rate = 能量掌控.默认.调整通用(i).调整专项("a",89).效率("a");
            for (int demand = 1; demand <= 128; demand++) {
                int charge = rate.所需出力(demand);
                assertEquals(charge,rate.试算("a",new 能量预算(0,demand)).占用());
                assertTrue(rate.可用(new 能量预算(0,charge)).出力() >= demand);
                assertTrue(rate.可用(new 能量预算(0,charge-1)).出力() < demand);
            }
        }
        assertEquals(Integer.MAX_VALUE,new 转换效率(1,10000).所需出力(Integer.MAX_VALUE));
    }

    @Test public void 记录独立且按专项往返存档() {
        var initial = 能量掌控.默认;
        var next = initial.调整通用(75).调整专项("weave",80);
        var data = 能量掌控.CODEC.encodeStart(JsonOps.INSTANCE,next).getOrThrow();
        assertEquals(next,能量掌控.CODEC.parse(JsonOps.INSTANCE,data).getOrThrow());
        assertEquals(转换效率.无损,initial.效率("weave"));
        assertEquals(initial.调整通用(75),next.调整专项("weave",100));
        assertThrows(IllegalArgumentException.class, () -> next.调整通用(0));
        assertThrows(IllegalArgumentException.class, () -> next.调整专项("a",101));
        assertThrows(IllegalArgumentException.class, () -> new 转换效率(11,10));
        assertThrows(IllegalArgumentException.class, () -> new 能量预算(Double.NaN,1));
    }
}
