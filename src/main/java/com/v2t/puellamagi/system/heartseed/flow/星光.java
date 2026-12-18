package com.v2t.puellamagi.system.heartseed.flow;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

/** 旁观者只需两个相邻位置。静止时不再同步，迟到的观察者直接看当前位置。 */
public record 星光(Vec3 前, Vec3 今, long 时刻) {
    public static final 星光 空 = new 星光(Vec3.ZERO, Vec3.ZERO, 0);
    public static final StreamCodec<ByteBuf, 星光> 编码 = StreamCodec.of((b, 星) -> {
        b.writeDouble(星.今.x).writeDouble(星.今.y).writeDouble(星.今.z);
        var 步 = 星.前.subtract(星.今);
        b.writeFloat((float)步.x).writeFloat((float)步.y).writeFloat((float)步.z).writeLong(星.时刻);
    }, b -> {
        var 今 = new Vec3(b.readDouble(), b.readDouble(), b.readDouble());
        return new 星光(今.add(b.readFloat(), b.readFloat(), b.readFloat()), 今, b.readLong());
    });
}
