package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.core.network.packets.s2c.魔力弹事件包;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ManaBoltTest {
    private final 魔力弹道 path = new 魔力弹道(new Vec3(0, 3, 5), new Vec3(0, 0, 1), 10, 3, 2, false);

    @Test public void 凝聚期间不移动且最后一段不超过射程() {
        assertEquals(0, path.距离(魔力弹道.凝聚时间), 0);
        assertEquals(1.5, path.距离(魔力弹道.凝聚时间 + .5), 0);
        assertEquals(10, path.距离(Math.ceil(path.寿命())), 0);
        assertEquals(new Vec3(0, 3, 15), path.位置(path.射程()));
    }

    @Test public void 发射和命中的网络往返保留弹道与接触位置() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var start = 魔力弹事件包.起始(5, path);
            var stop = 魔力弹事件包.命中(5, 4.125);
            start.encode(buf);
            stop.encode(buf);
            assertEquals(start, 魔力弹事件包.decode(buf));
            assertEquals(stop, 魔力弹事件包.decode(buf));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }
}
