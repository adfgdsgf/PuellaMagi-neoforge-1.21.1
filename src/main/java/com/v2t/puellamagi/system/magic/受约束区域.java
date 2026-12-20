package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;

/** 服务端按碰撞和阵营授予本人的接触集合。只同步变化，实际轮廓沿用已有的魔力快照。 */
public record 受约束区域(Set<标识> 各项) {
    public record 标识(UUID 来源,long 编号) {}
    public static final 受约束区域 空=new 受约束区域(Set.of());
    public 受约束区域 {各项=Set.copyOf(各项);}

    public static final StreamCodec<FriendlyByteBuf,受约束区域> 编码=StreamCodec.of(
            (b,v)->b.writeCollection(v.各项,(buf,k)->{
                buf.writeUUID(k.来源);
                buf.writeVarLong(k.编号);
            }),
            b->new 受约束区域(b.readCollection(HashSet::new,buf->new 标识(buf.readUUID(),buf.readVarLong()))));

    static 受约束区域 读取(Player 人) {
        return 人.getExistingData(模组附件.受场约束).orElse(空);
    }

    static void 同步(ServerPlayer 人,Set<标识> 新) {
        if(新==null || 新.isEmpty()) {
            if(人.hasData(模组附件.受场约束)) 人.removeData(模组附件.受场约束);
        } else if(!读取(人).各项.equals(新)) 人.setData(模组附件.受场约束,new 受约束区域(新));
    }
}
