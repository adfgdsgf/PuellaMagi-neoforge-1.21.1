package com.v2t.puellamagi.system.heartseed.flow;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

/** 只同步已经结算的世界位置。观察者不重复推演操作者的鼠标与碰撞。 */
public record 雾团快照(Vec3 位置,float 半径,操纵意图.方式 模式) {
    public static boolean 牵引中(net.minecraft.world.entity.player.Player p) {
        return p!=null && p.getExistingData(com.v2t.puellamagi.core.registry.模组附件.魔力显现)
                .map(v->v.模式==操纵意图.方式.随行 || v.模式==操纵意图.方式.引导).orElse(false);
    }

    public static final 雾团快照 空=new 雾团快照(Vec3.ZERO,0,操纵意图.方式.收回);
    public static final StreamCodec<FriendlyByteBuf,雾团快照> 编码=StreamCodec.of(
            (b,v)->{b.writeVec3(v.位置());b.writeFloat(v.半径());b.writeEnum(v.模式());},
            b->new 雾团快照(b.readVec3(),b.readFloat(),b.readEnum(操纵意图.方式.class)));
}
