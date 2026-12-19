package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.workspace.魔力试样;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.v2t.puellamagi.system.heartseed.workspace.空间笔迹;
import java.util.Optional;

/** 只有描线提交局部采样点。其余操作只提交意图，由服务端从本人的作品册取回结构。 */
public record 试样操纵包(试样操纵.动作 动作,魔力试样.部件 部件,int 编号,Optional<空间笔迹> 笔) implements CustomPacketPayload {
    public 试样操纵包(试样操纵.动作 动作,魔力试样.部件 部件) { this(动作,部件,0,Optional.empty()); }

    public static final Type<试样操纵包> TYPE=new Type<>(资源工具.本mod("c2s/mana_studio"));
    public static final StreamCodec<FriendlyByteBuf,试样操纵包> 编码=StreamCodec.of((b,p)->{
        b.writeEnum(p.动作).writeEnum(p.部件);
        b.writeVarInt(p.编号);
        if (p.动作==试样操纵.动作.描线) {
            var 笔=p.笔.orElseThrow();
            b.writeByte(笔.首()).writeByte(笔.尾());
            b.writeCollection(笔.轨迹(),FriendlyByteBuf::writeVec3);
        }
    },b->{
        var 动作=b.readEnum(试样操纵.动作.class);
        var 部件=b.readEnum(魔力试样.部件.class);
        int 号=b.readVarInt();
        if (动作!=试样操纵.动作.描线) return new 试样操纵包(动作,部件,号,Optional.empty());
        int 首=b.readByte(),尾=b.readByte();
        var 点=b.readCollection(FriendlyByteBuf.limitValue(java.util.ArrayList::new,空间笔迹.采样数),FriendlyByteBuf::readVec3);
        return new 试样操纵包(动作,部件,号,Optional.of(new 空间笔迹(首,尾,点)));
    });
    @Override public Type<试样操纵包> type() {return TYPE;}
    public static void handle(试样操纵包 包,IPayloadContext ctx) {
        if (包.动作==试样操纵.动作.引出) return;
        if (ctx.player() instanceof ServerPlayer 人) 试样操纵.操作(人,包.动作,包.部件,包.编号,包.笔);
    }
}
