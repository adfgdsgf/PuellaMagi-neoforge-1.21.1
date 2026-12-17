package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.system.heartseed.weave.丝线快照;
import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static org.junit.Assert.*;

public class ThreadDynamicsTest {
    private static final Vec3 A = new Vec3(-2, .5, .5), B = new Vec3(3, .5, .5);
    private static final 张力 spring = new 张力(.84, .72, new 受拉材料.截面(new 受拉材料(.8, 1), 1));
    private static final 张力.端 hand = new 张力.端(A, Vec3.ZERO, 1);

    @Test public void 线松弛没有推力且绷断不产生最后一击() {
        var pin = new 张力.端(B, Vec3.ZERO, 0);
        var slack = spring.求解(hand, pin, List.of(), 6);
        assertEquals(Vec3.ZERO, slack.起点增速());
        assertFalse(slack.断裂());
        var snap = spring.求解(hand, pin, List.of(), 1);
        assertTrue(snap.断裂());
        assertEquals(Vec3.ZERO, snap.起点增速());
    }

    @Test public void 固定端不动而轻物更容易拉动() {
        var block = spring.求解(hand, new 张力.端(B, Vec3.ZERO, 0), List.of(), 4);
        assertEquals(.21, block.起点增速().x, 1e-6);
        assertEquals(0, block.终点增速().length(), 1e-6);
        var item = spring.求解(hand, new 张力.端(B, Vec3.ZERO, 8), List.of(), 4);
        assertTrue(item.起点增速().x > 0);
        assertEquals(-8 * item.起点增速().x, item.终点增速().x, 1e-6);
    }

    @Test public void 力沿折线两侧而不穿过拐角() {
        var turn = new Vec3(A.x, A.y, 2);
        var other = new 张力.端(new Vec3(B.x, B.y, 2), Vec3.ZERO, 1);
        var force = spring.求解(hand, other, List.of(turn), 6);
        assertTrue(force.起点增速().z > 0);
        assertTrue(force.终点增速().x < 0);
        assertEquals(0, force.起点增速().x, 1e-6);
        assertEquals(0, force.终点增速().z, 1e-6);
    }

    @Test public void 径向限速保留切向速度() {
        var moving = new 张力.端(A, new Vec3(.8, 0, .35), 1);
        var pin = new 张力.端(B, Vec3.ZERO, 0);
        assertEquals(0, spring.求解(moving, pin, List.of(), 2).起点增速().length(), 1e-6);
    }

    private record 场景(List<AABB> blocks) implements 绕线路径.障碍 {
        @Override public Optional<AABB> 首个(Vec3 a, Vec3 b) {
            return blocks.stream().filter(box -> box.clip(a, b).isPresent())
                    .min(Comparator.comparingDouble(box -> a.distanceToSqr(box.clip(a, b).orElseThrow())));
        }
        @Override public boolean 空闲(Vec3 p) { return blocks.stream().noneMatch(b -> b.contains(p)); }
    }

    @Test public void 迎面遇到整面墙要走到外沿而非穿过内部接缝() {
        var boxes = new java.util.ArrayList<AABB>();
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++)
            boxes.add(new AABB(x,y,0,x+1,y+1,1));
        var wall = new 场景(boxes);
        var a = new Vec3(.5,.5,-3);
        var b = new Vec3(.5,.5,4);
        var path = 绕线路径.求解(a,b,List.of(),wall).orElseThrow();
        assertEquals(2,path.size());
        assertTrue(wall.首个(a,path.getFirst()).isEmpty());
        assertTrue(wall.首个(path.getFirst(),path.getLast()).isEmpty());
        assertTrue(wall.首个(path.getLast(),b).isEmpty());
        assertEquals(path,绕线路径.求解(a,b,path,wall).orElseThrow());
    }

    @Test public void 绕柱保持原侧并在拆除后恢复直线() {
        var pillar = new 场景(List.of(new AABB(0, -5, 0, 1, 5, 1)));
        var path = 绕线路径.求解(A, B, List.of(), pillar).orElseThrow();
        assertEquals(2, path.size());
        assertTrue(绕线路径.长度(A, B, path) > A.distanceTo(B));
        assertTrue(pillar.首个(A, path.getFirst()).isEmpty());
        assertTrue(pillar.首个(path.getFirst(), path.getLast()).isEmpty());
        assertTrue(pillar.首个(path.getLast(), B).isEmpty());
        assertEquals(path, 绕线路径.求解(A, B, path, pillar).orElseThrow());
        assertTrue(绕线路径.求解(A, B, path, new 场景(List.of())).orElseThrow().isEmpty());
    }

    @Test public void 方块柱的内部接缝不可通行() {
        var pillar = new 场景(java.util.stream.IntStream.range(-1, 3)
                .mapToObj(y -> new AABB(0, y, 0, 1, y + 1, 1)).toList());
        var a = new Vec3(.5, .62, -3.5);
        var b = new Vec3(.5, .62, 3.975);
        var path = 绕线路径.求解(a, b, List.of(), pillar).orElseThrow();
        assertEquals(2, path.size());
        assertTrue(pillar.首个(path.getFirst(), path.getLast()).isEmpty());
        for (var node : path) assertTrue(node.x < 0 || node.x > 1);
    }

    @Test public void 只用一个棱点即可绕开的斜线不绕远() {
        var pillar = new 场景(List.of(new AABB(0, -5, 0, 1, 5, 1)));
        var path = 绕线路径.求解(new Vec3(-1,.5,1.2), new Vec3(1.2,.5,-1), List.of(), pillar).orElseThrow();
        assertEquals(1, path.size());
    }

    @Test public void 收放在游戏刻之间连续且不会越过目标() {
        var state = new 丝线快照(Optional.empty(), Optional.of(B), 0, List.of(), 6, 2, .25, 30);
        assertEquals(6, state.长度(29), 0);
        assertEquals(5.375, state.长度(32.5), 0);
        assertEquals(2, state.长度(100), 0);
    }
}
