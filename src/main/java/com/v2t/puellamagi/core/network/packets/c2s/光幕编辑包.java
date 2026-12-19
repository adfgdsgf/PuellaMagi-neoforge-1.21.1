package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.workspace.光幕作品;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import io.netty.buffer.ByteBuf;
import java.util.Optional;

/** 本人试用空间的定量分布。没有世界目标、实战费用或伤害字段。空稿表示取消预览。 */
public record 光幕编辑包(long 会话, boolean 落定,Optional<光幕作品> 稿) implements CustomPacketPayload {
    public static final Type<光幕编辑包> TYPE=new Type<>(资源工具.本mod("c2s/mana_screens"));
    public static final StreamCodec<ByteBuf,光幕编辑包> 编码=StreamCodec.composite(
            ByteBufCodecs.VAR_LONG,光幕编辑包::会话,ByteBufCodecs.BOOL,光幕编辑包::落定,
            ByteBufCodecs.optional(ByteBufCodecs.fromCodec(光幕作品.编码)),光幕编辑包::稿,光幕编辑包::new);
    @Override public Type<光幕编辑包> type() {return TYPE;}
    public static void handle(光幕编辑包 包,IPayloadContext ctx) {
        if(ctx.player() instanceof ServerPlayer 人) 试样操纵.编辑(人,包.会话,包.落定,包.稿);
    }
}
