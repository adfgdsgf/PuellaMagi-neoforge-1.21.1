package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.client.heartseed.强化反馈;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 只传发生的接触，不将瞬间的冲击保留给稍后进入视野的人。 */
public record 受力显现包(int 实体,boolean 主动,float 强弱,Vec3 相对位置) implements CustomPacketPayload {
    public static final Type<受力显现包> TYPE=new Type<>(资源工具.本mod("s2c/body_contact"));
    private static final StreamCodec<FriendlyByteBuf,Vec3> 偏移=StreamCodec.of(
            (b,v)->b.writeVec3(v),FriendlyByteBuf::readVec3);
    public static final StreamCodec<FriendlyByteBuf,受力显现包> 编码=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,受力显现包::实体,ByteBufCodecs.BOOL,受力显现包::主动,
            ByteBufCodecs.FLOAT,受力显现包::强弱,偏移,受力显现包::相对位置,受力显现包::new);

    @Override public Type<受力显现包> type(){return TYPE;}
    public static void 接收(受力显现包 包,IPayloadContext ctx) {强化反馈.接收(包);}
}
