package com.v2t.puellamagi.client.transformation.model;

import net.minecraft.world.item.UseAnim;
import org.junit.Test;

import static org.junit.Assert.*;

public class SuspendedItemTest {
    @Test public void 双持不改变步行提裙和悬浮姿态() throws Exception {
        var actor = CuiqueAssetsTest.actor();
        assertNotNull(actor.gait.suspension());
        for (var mode : 玩家姿态.模式.values()) {
            for (int tick = 0; tick < 48; tick += 3) {
                var pose = new 玩家姿态(actor.gait, tick, mode);
                assertEquals(actor.matrices(pose, false, false), actor.matrices(pose, true, true));
            }
        }
    }

    @Test public void 连续操作手势维持而物品独立挥动() throws Exception {
        var style = CuiqueAssetsTest.actor().gait.suspension();
        var right = new 悬物动作.手势();
        var left = new 悬物动作.手势();
        for (int tick = 0; tick < 30; tick++) {
            right.update(tick % 6 < 4, false, UseAnim.NONE, 0);
            left.update(false, false, UseAnim.NONE, 0);
            var active = right.frame(false, tick, tick % 6 / 6f, 1);
            var idle = left.frame(true, tick, 0, 1);
            assertEquals(0, idle.gesture(), .001);
            assertTrue(style.target(idle).x > 0 && style.target(active).x < 0);
            if (tick >= 4) {
                assertEquals(1, active.gesture(), .001);
                if (tick % 6 == 0) assertEquals(0, active.strike(), .001);
                if (tick % 6 == 3) assertEquals(1, active.strike(), .001);
            }
        }
        for (int i = 0; i < 14; i++) right.update(false, false, UseAnim.NONE, 0);
        assertEquals(0, right.frame(false, 44, 0, 1).gesture(), .001);
    }

    @Test public void 不挥手的持续使用也能起手并渐退() {
        for (var type : UseAnim.values()) {
            var hand = new 悬物动作.手势();
            for (int i = 0; i < 20; i++) hand.update(false, true, type, i);
            var frame = hand.frame(true, 20, 0, 1);
            assertEquals(type, frame.use());
            assertEquals(1, frame.gesture(), .001);
            assertEquals(1, frame.intensity(), .001);
            hand.update(false, false, UseAnim.NONE, 0);
            var release = hand.frame(true, 21, 0, 1);
            assertTrue(release.intensity() < 1 && release.intensity() > 0);
            assertEquals(1, release.gesture(), .001);
        }
    }
}
