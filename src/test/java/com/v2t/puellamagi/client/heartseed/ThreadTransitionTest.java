package com.v2t.puellamagi.client.heartseed;

import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ThreadTransitionTest {
    private static final 丝线手位 右 = new 丝线手位(HumanoidArm.RIGHT, false);
    private static final 丝线手位 左 = new 丝线手位(HumanoidArm.LEFT, false);
    private static final 丝线手位 悬 = new 丝线手位(HumanoidArm.RIGHT, true);

    @Test public void 有托物点时整段过渡都从同一个点引出() {
        var item = new Vec3(1,2,3);
        var axis = new Vec3(0,0,1);
        var bundle = new 悬浮丝束(Vec3.ZERO,new Vec3(1,0,0),new Vec3(0,1,0),axis,12,true,java.util.Optional.of(item));
        for (double force : new double[]{0,.25,.5,.75,1}) {
            var pose = new 丝线过渡.尾姿(axis,force);
            for (int side : new int[]{-1,1}) {
                for (int strand = 0; strand < 2; strand++)
                    assertEquals(item,bundle.取点(0,side,strand,pose));
                assertEquals(bundle.出口(side,pose),bundle.取点(1,side,0,pose));
            }
        }
    }

    @Test public void 两种视角的悬浮丝末端与主线出口重合() {
        for (boolean local : new boolean[]{true,false}) {
            var axis = new Vec3(0,0,1);
            var bundle = new 悬浮丝束(Vec3.ZERO,new Vec3(1,0,0),new Vec3(0,1,0),axis,15,local,java.util.Optional.empty());
            for (int side : new int[]{-1,1}) {
                var pose = new 丝线过渡.尾姿(bundle.引向(side,axis.scale(7)),1);
                assertEquals(0,bundle.取点(1,side,1,pose).distanceTo(bundle.出口(side,pose)),1e-9);
                var free = new 丝线过渡.尾姿(Vec3.ZERO,0);
                assertTrue(bundle.出口(side,free).distanceTo(bundle.出口(side,pose)) > .01);
                assertEquals(bundle.取点(0,side,0,free),bundle.取点(0,side,0,pose));
            }
        }
    }

    @Test public void 持有时收束悬浮自由端最后一根消失后展开() {
        var motion = new 丝线过渡();
        assertEquals(1, motion.自由长度(10,0), 0);
        assertEquals(.5, motion.自由长度(12,.5), 0);
        assertEquals(0, motion.自由长度(14,1), 0);
        assertEquals(0, motion.自由长度(40,1), 0);
        assertEquals(.5, motion.自由长度(44,0), 0);
        assertEquals(1, motion.自由长度(48,0), 0);
    }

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
