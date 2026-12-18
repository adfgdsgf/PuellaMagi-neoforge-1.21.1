package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.横向接触;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.Assert.*;

public class ThreadSnapshotTest {
    private static final Vec3 A = new Vec3(5, 2, 8);
    private static final 丝线快照 活线 = new 丝线快照(Optional.of(A), Optional.empty(), 172,
            List.of(new Vec3(2, 0, 1)), 7, 3, .25, 20);

    @Test public void 环绕同步保留已展开的实际出力() {
        var group = new 环绕线组(List.of(new 环绕线组.线(List.of(A,Vec3.ZERO),3)),12);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            环绕线组.CODEC.encode(buf,group);
            assertEquals(group,环绕线组.CODEC.decode(buf));
            assertFalse(buf.isReadable());
        } finally { buf.release(); }
    }

    @Test public void 多线甩动状态按编号同步且不改变其他轨迹() {
        var group = new 线组快照(List.of(new 线组快照.条目(7,活线,true,true), new 线组快照.条目(0,丝线快照.准备)),true,new Vec3(0,0,.8));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            线组快照.CODEC.encode(buf,group);
            assertEquals(group,线组快照.CODEC.decode(buf));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }

    @Test public void 随行跟随地形并保留主动放出的余量() {
        var hand = new 丝线快照(Optional.empty(),Optional.empty(),172,List.of(),4,4,.25,20);
        assertEquals(7,hand.工作长度(21,7),0);
        assertEquals(2,hand.工作长度(22,2),0);
        assertFalse(hand.收紧中(21));
        assertTrue(hand.随行(21,7));
        assertFalse(活线.随行(100,7));
        var reel = hand.定长(7,22).收放(6,.25,22);
        assertTrue(reel.收紧中(26));
        assertFalse(reel.收紧中(27));
        assertTrue(reel.随行(27,7));
        assertEquals(6.75,reel.工作长度(23,7),0);
        var slack = hand.收放(5,.25,22);
        assertFalse(slack.随行(27,3));
        assertTrue(slack.随行(27,6));
        assertEquals(5,slack.工作长度(27,3),0);
        assertEquals(6,slack.工作长度(27,6),0);
        assertEquals(4,活线.定长(4,22).工作长度(27,7),0);
    }

    @Test public void 连续收线提速但不突破限速且并股不改变长度() {
        var single = 活线.收放(6, .25, 1, .6, 20);
        assertEquals(.25, single.速度(), 0);
        var fast = single.收放(.5, .25, 1, .6, 20);
        assertEquals(.6, fast.速度(), 0);
        assertEquals(fast.长度(24), fast.并股(2).长度(24), 0);
        assertEquals(.25, fast.收放(12, .25, 1, .6, 24).速度(), 0);
    }

    @Test public void 切换收放方向保留支点且从实际长度开始() {
        var changed = 活线.收放(10, .5, 24);
        assertEquals(6, changed.长度(24), 0);
        assertEquals(6.5, changed.长度(25), 0);
        assertEquals(活线.支点(), changed.支点());
        assertEquals(10, changed.长度(200), 0);
    }

    @Test public void 准备态手持端与固定端均可完整往返() {
        var fixed = new 丝线快照(Optional.empty(), Optional.of(A), 0, List.of(), 6, 6, .25, 11);
        var held = new 丝线快照(Optional.of(Vec3.ZERO), Optional.of(A), 0, List.of(), 6, 6, .25, 11,
                List.of(new 横向接触(0, 45, true), new 横向接触(0, 91, false)), 4);
        assertEquals(2, held.线径倍率(), 0);
        assertEquals(held.接触(), held.收放(5, .2, 14).接触());
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var moving = 活线.绕过(活线.支点(), List.of(new 横向接触(1,45,false)));
            var hand = fixed.绕过(List.of(),List.of(new 横向接触(0,45,true)));
            for (var state : List.of(丝线快照.准备, fixed, 活线, held, moving, hand)) {
                丝线快照.CODEC.encode(buf, state);
                assertEquals(state, 丝线快照.CODEC.decode(buf));
                assertFalse(buf.isReadable());
            }
        } finally {
            buf.release();
        }
    }

    @Test public void 两端都能跟随实体且停操后保留路径和限长() {
        var link = new 丝线快照(Optional.empty(),Optional.empty(),42,List.of(A),
                4,4,.25,20,List.of(),1,41,6);
        assertFalse(link.手持());
        assertFalse(link.随行(21,8));
        assertEquals(4,link.工作长度(21,8),0);
        assertThrows(IllegalArgumentException.class,() -> link.绕过(List.of(A),List.of(new 横向接触(0,41,false))));
        var parked = new 线组快照(List.of(new 线组快照.条目(3,link.收放(3,.3,25).并股(2))),false);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            线组快照.CODEC.encode(buf,parked);
            assertEquals(parked,线组快照.CODEC.decode(buf));
            assertFalse(buf.isReadable());
        } finally { buf.release(); }
    }

    @Test public void 手持随行在上限处保留伸长量() {
        var hand = new 丝线快照(Optional.empty(),Optional.empty(),14,List.of(),3,3,.25,20).限制(4);
        assertEquals(4,hand.工作长度(22,5.5),0);
        assertEquals(2,hand.工作长度(23,2),0);
    }

    @Test public void 线端目标和未连接的准备态不能成为侧压() {
        var contacts=List.of(new 横向接触(0,172,false));
        assertThrows(IllegalArgumentException.class,() -> 活线.绕过(List.of(),contacts));
        assertThrows(IllegalArgumentException.class,() -> 丝线快照.准备.绕过(List.of(),contacts));
    }
}
