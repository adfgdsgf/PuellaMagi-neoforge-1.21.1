package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.system.adaptation.content.fire.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class FireRuntimeTest {
    @Test public void 每刻攻击尝试不覆盖实际受伤基准() {
        var 节律 = new 火焰伤害节律();
        节律.记录实际命中(0);
        节律.记录实际命中(10);
        for (int t = 11; t < 30; t++) assertTrue(节律.应拦截(t, 0.5));
        assertFalse(节律.应拦截(30, 0.5));
        节律.记录实际命中(30);
        assertTrue(节律.应拦截(49, 0.5));
        assertFalse(节律.应拦截(50, 0.5));
        assertFalse(节律.应拦截(31, 0));
        assertTrue(节律.应拦截(1000, 1));
    }

    @Test public void 两种实际频率分别建立基准() {
        var 慢 = new 火焰伤害节律();
        慢.记录实际命中(0);
        慢.记录实际命中(20);
        assertTrue(慢.应拦截(59, 0.5));
        assertFalse(慢.应拦截(60, 0.5));
    }

    @Test public void 燃烧总时长线性缩短而非逐刻乘剩余量() {
        for (double 进度 : new double[]{0, 0.1, 0.2, 0.5, 0.9}) {
            var 消耗 = new 燃烧时间消耗();
            int 剩余 = 200;
            int 用时 = 0;
            while (剩余 > 0) {
                剩余 = 消耗.推进(剩余 - 1, 进度);
                用时++;
            }
            assertEquals(200 * (1 - 进度), 用时, 1);
        }
    }

    @Test public void 站火增加时间不触发剩余量再次折算() {
        var 消耗 = new 燃烧时间消耗();
        int 剩余 = 160;
        for (int t = 0; t < 10; t++) 剩余 = 消耗.推进(剩余, 0.2);
        assertEquals(158, 剩余);
        assertEquals(0, 消耗.推进(160, 1));
    }

    @Test public void 火焰共享路线可选且只启动一条路线() {
        var 内容 = new 火焰适应内容();
        var 记录 = new 适应记录(内容.获取现象ID());
        assertEquals(1, 内容.获取候选路线(null, 记录.获取快照(null), null).size());
        var 路线 = 内容.获取全部路线().get(0);
        assertEquals(java.util.List.of(路线), 内容.获取候选路线(null, 记录.获取快照(路线.获取ID()), null));
    }

    @Test public void 当前路线存档加载后保留时间并继续增长() {
        var 内容 = new 火焰适应内容();
        var 路线 = 内容.获取全部路线().get(0);
        var 原记录 = new 适应记录(内容.获取现象ID());
        var 开始 = new com.v2t.puellamagi.api.adaptation.适应推进结果(
                路线.获取ID(), false, new net.minecraft.nbt.CompoundTag(),
                new net.minecraft.nbt.CompoundTag(), java.util.Set.of(), 300, 1);
        原记录.应用(开始, null);
        assertEquals(1L, 原记录.获取快照(null).本轮已用时间());

        var 重载 = 适应记录.加载(原记录.保存());
        assertEquals(路线.获取ID(), 重载.获取快照(null).当前路线ID());
        assertEquals(1L, 重载.获取快照(null).本轮已用时间());
        重载.推进时间();
        assertEquals(2L, 重载.获取快照(null).本轮已用时间());
    }

}
