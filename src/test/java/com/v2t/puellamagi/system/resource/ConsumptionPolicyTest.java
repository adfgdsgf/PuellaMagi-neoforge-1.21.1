package com.v2t.puellamagi.system.resource;

import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.本相;
import com.v2t.puellamagi.system.resource.impl.污浊度资源;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class ConsumptionPolicyTest {
    @Test public void 三类消费资源共用规则且不干预本相() {
        for (boolean creative : new boolean[]{false,true}) {
            for (boolean ability : new boolean[]{false,true}) {
                for (var type : List.of(出力占用.INSTANCE,魔力值.INSTANCE,污浊度资源.INSTANCE))
                    assertEquals(creative || ability,资源管理器.免耗(type,creative,ability));
                assertFalse(资源管理器.免耗(本相.INSTANCE,creative,ability));
            }
        }
    }

    @Test public void 切换模式时持续效果保留恢复原价并释放超额部分() {
        var pool = new 出力分配();
        var a = ResourceLocation.parse("test:a");
        var b = ResourceLocation.parse("test:b");
        var closed = new ArrayList<ResourceLocation>();
        assertTrue(pool.调整(a,24,100,0,()->closed.add(a)));
        assertTrue(pool.瞬发(15,100,0));
        pool.设置免耗(true);
        assertTrue(pool.已占用(a));
        assertEquals(0,pool.用量(0));
        assertTrue(pool.调整(b,90,0,0,()->closed.add(b)));
        assertTrue(pool.瞬发(200,0,0));
        pool.收缩(0,0);
        assertTrue(closed.isEmpty());
        assertEquals(0,pool.用量(0));
        pool.设置免耗(false);
        assertEquals(114,pool.用量(0));
        pool.收缩(100,0);
        assertEquals(List.of(b),closed);
        assertEquals(24,pool.用量(1));
    }
}
