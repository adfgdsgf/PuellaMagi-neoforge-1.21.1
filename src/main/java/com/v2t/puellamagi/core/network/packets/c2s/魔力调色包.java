package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record 魔力调色包(int 色值) implements CustomPacketPayload {
    public static final Type<魔力调色包> TYPE=new Type<>(资源工具.本mod("c2s/mana_tint"));
    public static final StreamCodec<FriendlyByteBuf,魔力调色包> 编码=ByteBufCodecs.INT
            .map(魔力调色包::new,魔力调色包::色值).cast();
    @Override public Type<魔力调色包> type() {return TYPE;}
    public static void 接收(魔力调色包 包,IPayloadContext ctx) {
        if(ctx.player() instanceof ServerPlayer p && (包.色值 & ~0xffffff)==0
                && 魔力底色.读取(p).值()!=包.色值) p.setData(模组附件.个人魔力色,new 魔力底色(包.色值));
    }
}
