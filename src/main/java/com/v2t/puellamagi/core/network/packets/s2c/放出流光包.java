package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.client.heartseed.放出流光;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.放出阵列;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.List;

/** 每位施法者一帧，所有分支共用包头。空帧同时结束蓄力和引导。 */
public record 放出流光包(int 来源,float 蓄力,List<光路> 光路组) implements CustomPacketPayload {
    public record 光路(Vec3 末端,float 半径) {}
    public static final Type<放出流光包> TYPE=new Type<>(资源工具.本mod("s2c/burst_flow"));
    @Override public Type<放出流光包> type() {return TYPE;}
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(来源);
        buf.writeFloat(蓄力);
        buf.writeCollection(光路组,(b,路)->{
            b.writeVec3(路.末端);
            b.writeFloat(路.半径);
        });
    }
    public static 放出流光包 decode(FriendlyByteBuf buf) {
        return new 放出流光包(buf.readVarInt(),buf.readFloat(),buf.readCollection(
                FriendlyByteBuf.limitValue(java.util.ArrayList::new,放出阵列.最大分支),
                b->new 光路(b.readVec3(),b.readFloat())));
    }
    public static void handle(放出流光包 包,IPayloadContext ctx) {放出流光.更新(包);}
}
