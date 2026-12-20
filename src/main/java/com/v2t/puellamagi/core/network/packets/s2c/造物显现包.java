package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.flow.雾群快照;
import com.v2t.puellamagi.system.heartseed.weave.线组快照;
import com.v2t.puellamagi.system.heartseed.weave.垂线快照;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.UUID;

/** 只发给看得到结构、但没有追踪施术者的观察者。空快照撤下这一份显示。 */
public record 造物显现包(ResourceLocation 维度, UUID 编号, UUID 归属, int 底色, Vec3 原点, 雾群快照 雾, 线组快照 线, 垂线快照 尾)
        implements CustomPacketPayload {
    public static final Type<造物显现包> TYPE=new Type<>(资源工具.本mod("s2c/construct"));
    public static final StreamCodec<FriendlyByteBuf,造物显现包> 编码=StreamCodec.ofMember(造物显现包::写入,造物显现包::读取);
    public static 造物显现包 撤下(ResourceLocation 维度,UUID 编号) {
        return new 造物显现包(维度,编号,编号,0,Vec3.ZERO,null,null,null);
    }

    public boolean 空() { return 雾==null && 线==null && 尾==null; }
    @Override public Type<造物显现包> type() { return TYPE; }

    private void 写入(FriendlyByteBuf b) {
        b.writeResourceLocation(维度);
        b.writeUUID(编号);
        b.writeUUID(归属);
        b.writeInt(底色);
        b.writeVec3(原点);
        b.writeNullable(雾,雾群快照.编码);
        b.writeNullable(线,线组快照.CODEC);
        b.writeNullable(尾,垂线快照.CODEC);
    }
    private static 造物显现包 读取(FriendlyByteBuf b) {
        return new 造物显现包(b.readResourceLocation(),b.readUUID(),b.readUUID(),b.readInt(),b.readVec3(),
                b.readNullable(雾群快照.编码),b.readNullable(线组快照.CODEC),b.readNullable(垂线快照.CODEC));
    }
    public static void 接收(造物显现包 包, IPayloadContext ctx) {
        com.v2t.puellamagi.client.heartseed.造物显示.接收(包);
    }
}
