package com.v2t.puellamagi.client.heartseed;

import net.minecraft.world.entity.HumanoidArm;
import org.junit.Test;

import static org.junit.Assert.*;

public class ThreadPlacementTest {
    @Test public void 左右惯用手都优先选空手() {
        for (var main : HumanoidArm.values()) {
            assertEquals(new 丝线手位(main, false), 丝线手位.选择(main, true, true));
            assertEquals(new 丝线手位(main, false), 丝线手位.选择(main, true, false));
            assertEquals(new 丝线手位(main.getOpposite(), false), 丝线手位.选择(main, false, true));
            assertEquals(new 丝线手位(main, true), 丝线手位.选择(main, false, false));
        }
    }
}
