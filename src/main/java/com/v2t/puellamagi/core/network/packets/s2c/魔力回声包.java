package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.client.heartseed.workspace.魔力团绘制;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import io.netty.buffer.ByteBuf;

/** 只回传本人作品的局部位置，不传经过者身份或世界坐标。 */
public record 魔力回声包(long 编号,float 位置,float 强度) implements CustomPacketPayload {
    public static final Type<魔力回声包> TYPE=new Type<>(资源工具.本mod("s2c/mana_echo"));
    public static final StreamCodec<ByteBuf,魔力回声包> 编码=StreamCodec.composite(
            ByteBufCodecs.VAR_LONG,魔力回声包::编号,ByteBufCodecs.FLOAT,魔力回声包::位置,
            ByteBufCodecs.FLOAT,魔力回声包::强度,魔力回声包::new);
    @Override public Type<魔力回声包> type() {return TYPE;}
    public static void 接收(魔力回声包 包,IPayloadContext 上下文) {
        魔力团绘制.回响(上下文.player(),包.编号(),包.位置(),包.强度());
    }
}
