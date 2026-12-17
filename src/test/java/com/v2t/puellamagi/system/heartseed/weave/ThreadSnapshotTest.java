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

    @Test public void 线端目标和未连接的准备态不能成为侧压() {
        var contacts=List.of(new 横向接触(0,172,false));
        assertThrows(IllegalArgumentException.class,() -> 活线.绕过(List.of(),contacts));
        assertThrows(IllegalArgumentException.class,() -> 丝线快照.准备.绕过(List.of(),contacts));
    }
}
