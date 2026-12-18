package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.workspace.魔力试样;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 只传操作和局部编号，不允许客户端提交世界坐标、他人身份或魔力量。 */
public record 试样操纵包(试样操纵.动作 动作, 魔力试样.部件 部件) implements CustomPacketPayload {
    public static final Type<试样操纵包> TYPE=new Type<>(资源工具.本mod("c2s/mana_studio"));
    public static final StreamCodec<FriendlyByteBuf,试样操纵包> 编码=StreamCodec.of(
            (b,p)->b.writeEnum(p.动作).writeEnum(p.部件),
            b->new 试样操纵包(b.readEnum(试样操纵.动作.class),b.readEnum(魔力试样.部件.class)));
    @Override public Type<试样操纵包> type() {return TYPE;}
    public static void handle(试样操纵包 包,IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer 人) 试样操纵.操作(人,包.动作,包.部件);
    }
}
