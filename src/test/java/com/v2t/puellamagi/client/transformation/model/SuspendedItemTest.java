package com.v2t.puellamagi.client.transformation.model;

import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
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

    @Test public void 不同距离凿击以工具端命中且左右手对称到达() {
        var idle = new Vector3f(.55f, -.1f, -1);
        for (float side : new float[]{-1, 1}) {
            for (float range : new float[]{1.9f, 3.9f, 5f}) {
                var hit = new Vector3f(.1f, -.2f, -range);
                var pose = 操作轨迹.sample(操作轨迹.类别.凿击, .59f, side, 1, idle, hit);
                var tip = new Vector3f(-.28f, .29f, 0).mul(pose.size()).rotate(pose.rotation()).add(pose.center());
                assertEquals(0, tip.distance(hit), .0001);
                assertEquals(1, pose.contact(), .001);
                var rest = 操作轨迹.sample(操作轨迹.类别.凿击, 0, side, 0, idle, hit);
                assertEquals(idle, rest.center());
            }
        }
    }

    @Test public void 切换命中位置插值且挥空不保留旧定位() {
        var hand = new 悬物动作.手势();
        for (int tick = 0; tick < 5; tick++) {
            hand.update(true, false, UseAnim.NONE, 0);
            hand.aim(new 操作目标(new Vec3(0, 0, 2), false));
        }
        hand.update(true, false, UseAnim.NONE, 0);
        hand.aim(new 操作目标(new Vec3(0, 0, 4), false));
        assertEquals(3, hand.frame(false, 6, .5f, .5f).target().point().z, .001);
        hand.update(true, false, UseAnim.NONE, 0);
        hand.aim(null);
        float previous = hand.frame(false, 7, .5f, 1).extension();
        assertEquals(1, previous, .0001);
        for (int i = 0; i < 7; i++) {
            hand.update(true, false, UseAnim.NONE, 0);
            hand.aim(null);
            var frame = hand.frame(false, 8+i, .5f, 1);
            assertTrue(frame.extension() <= previous && previous - frame.extension() < .31f);
            assertEquals(1, frame.gesture(), .0001);
            previous = frame.extension();
        }
        assertNull(hand.frame(false, 15, .5f, 1).target());
    }

    @Test public void 弓随使用时间逐步蓄力且松弦后回弹归位() {
        var hand = new 悬物动作.手势();
        float last = 0;
        for (int tick = 0; tick <= 24; tick++) {
            hand.update(false, true, UseAnim.BOW, tick);
            var pose = 张弓姿态.sample(hand.frame(false, tick, 0, 1));
            assertTrue(pose.tension() >= last && pose.tension() <= 1);
            assertEquals(0, pose.recoil(), .001);
            last = pose.tension();
        }
        assertEquals(1, last, .001);
        hand.update(false, false, UseAnim.NONE, 0);
        assertTrue(张弓姿态.sample(hand.frame(false, 25, 0, 1)).recoil() > 0);
        for (int i = 0; i < 6; i++) hand.update(false, false, UseAnim.NONE, 0);
        var pose = 张弓姿态.sample(hand.frame(false, 32, 0, 1));
        assertEquals(0, pose.tension(), .001);
        assertEquals(0, pose.recoil(), .001);
    }
}
