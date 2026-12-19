package com.v2t.puellamagi.foundation.data;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import java.util.function.Consumer;
import java.util.function.Function;

/** 复用已有的几何编码，缓冲只活到本次读写结束。 */
public final class 存档字节 {
    private 存档字节() {}
    public static byte[] 写(Consumer<FriendlyByteBuf> 写入) {
        var b = new FriendlyByteBuf(Unpooled.buffer());
        try {
            写入.accept(b);
            byte[] data = new byte[b.readableBytes()];
            b.readBytes(data);
            return data;
        } finally { b.release(); }
    }
    public static <T> T 读(byte[] data, Function<FriendlyByteBuf,T> 读取) {
        var b = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        try {
            T result = 读取.apply(b);
            if (b.isReadable()) throw new IllegalArgumentException("造物记录有剩余数据");
            return result;
        } finally { b.release(); }
    }
}
