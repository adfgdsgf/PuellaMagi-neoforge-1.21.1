package com.v2t.puellamagi.system.transformation;

import org.junit.Test;
import static org.junit.Assert.*;

public class TransformationTest {
    @Test public void 演出边界与解除() {
        for (var motion:变身演出.动画.values()) {
            var state = new 变身能力();
            state.设置变身状态(true);
            state.开始演出(motion, 40);
            assertNull(state.当前演出(39));
            assertNotNull(state.当前演出(40));
            assertNotNull(state.当前演出(39+motion.ticks));
            assertNull(state.当前演出(40+motion.ticks));
            state.解除(50,5);
            assertNull(state.当前演出(50));
            assertEquals(100,state.剩余冷却(50));
            assertEquals(1,state.剩余冷却(149));
            assertEquals(0,state.剩余冷却(150));
        }
    }

    @Test public void 同步不重播且冷却不因存取重置() {
        var state = new 变身能力();
        state.设置变身状态(true);
        state.设置模型(变身演出.内置);
        state.开始演出(变身演出.动画.fast, 1000);
        var copy = new 变身能力();
        copy.从NBT读取(state.写入NBT());
        assertEquals(变身演出.内置,copy.获取模型());
        assertEquals(.5f,copy.当前演出(1035).进度(1035,0),.001f);
        state.解除(1040,5);
        copy.从NBT读取(state.写入NBT());
        assertNull(copy.当前演出(1041));
        assertEquals(99,copy.剩余冷却(1041));
        copy.解除(1041,0);
        assertEquals(0,copy.剩余冷却(1041));
    }

    @Test public void 原貌与无效路径不发起演出() {
        assertFalse(变身演出.无.可用());
        assertTrue(变身演出.默认.可用());
        assertFalse(new 变身演出(变身演出.id("ysm/../invalid"),变身演出.动画.fast).可用());
    }
}
