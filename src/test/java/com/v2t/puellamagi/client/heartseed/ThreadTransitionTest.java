package com.v2t.puellamagi.client.heartseed;

import net.minecraft.world.entity.HumanoidArm;
import org.junit.Test;

import static org.junit.Assert.*;

public class ThreadTransitionTest {
    private static final 丝线手位 右 = new 丝线手位(HumanoidArm.RIGHT, false);
    private static final 丝线手位 左 = new 丝线手位(HumanoidArm.LEFT, false);
    private static final 丝线手位 悬 = new 丝线手位(HumanoidArm.RIGHT, true);

    @Test public void 换手时各自从前臂向掌心生长且不产生悬浮线() {
        var a = new 丝线过渡();
        a.更新(右, 0);
        assertEquals(1, a.更新(右, 8).右(), 0);
        a.更新(左, 9);
        var mid = a.更新(左, 13);
        assertEquals(0, mid.悬浮(), 0);
        for (int sign : new int[]{-1, 1}) {
            assertEquals(1, 丝线过渡.帧.缠绕量(mid.手臂(sign), .9), 0);
            assertEquals(0, 丝线过渡.帧.缠绕量(mid.手臂(sign), .1), 0);
        }
        assertEquals(new 丝线过渡.帧(1, 0, 0), a.更新(左, 17));
    }

    @Test public void 反复切换不清零也不跳到目标位置() {
        var a = new 丝线过渡();
        a.更新(左, 1);
        a.更新(悬, 9);
        var mid = a.更新(悬, 12.25);
        assertTrue(mid.悬浮() > 0 && mid.悬浮() < 1);
        assertEquals(mid, a.更新(右, 12.25));
        assertEquals(new 丝线过渡.帧(0, 1, 0), a.更新(右, 20.25));
    }
}
