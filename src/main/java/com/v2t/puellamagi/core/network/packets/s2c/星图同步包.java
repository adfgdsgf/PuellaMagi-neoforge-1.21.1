package com.v2t.puellamagi.core.network.packets.s2c;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.flow.星图册;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Optional;

public record 星图同步包(boolean 重置, List<星图册.图页> 写入, Optional<ResourceLocation> 移除) implements CustomPacketPayload {
    public static final int 每批 = 24;
    public static final Type<星图同步包> TYPE = new Type<>(资源工具.本mod("s2c/star_charts"));
    private static final Codec<星图同步包> 编码 = RecordCodecBuilder.create(b -> b.group(
            Codec.BOOL.fieldOf("reset").forGetter(星图同步包::重置),
            Codec.list(星图册.图页.编码,0,每批).fieldOf("pages").forGetter(星图同步包::写入),
            ResourceLocation.CODEC.optionalFieldOf("remove").forGetter(星图同步包::移除)
    ).apply(b,星图同步包::new));
    public static final StreamCodec<ByteBuf,星图同步包> CODEC = ByteBufCodecs.fromCodec(编码);
    @Override public Type<星图同步包> type() { return TYPE; }
    public static void handle(星图同步包 包,IPayloadContext 上下文) {
        星图册.读取(上下文.player()).合入(包.重置,包.写入,包.移除);
    }
}
