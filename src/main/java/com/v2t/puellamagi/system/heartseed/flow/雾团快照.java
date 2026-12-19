package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.球形表面;
import com.v2t.puellamagi.foundation.world.移动表面;
import com.v2t.puellamagi.system.magic.魔力表面;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

/** 只同步已经结算的世界位置。观察者不重复推演操作者的鼠标与碰撞。 */
public record 雾团快照(Vec3 位置,float 半径,操纵意图.方式 模式,int 平移参照) {
    public static boolean 牵引中(net.minecraft.world.entity.player.Player p) {
        return p!=null && p.getExistingData(com.v2t.puellamagi.core.registry.模组附件.魔力显现)
                .map(v->v.模式.接手中()).orElse(false);
    }

    public static final 雾团快照 空=new 雾团快照(Vec3.ZERO,0,操纵意图.方式.收回,移动表面.无参照);
    public static final StreamCodec<FriendlyByteBuf,雾团快照> 编码=StreamCodec.of(
            (b,v)->{b.writeVec3(v.位置());b.writeFloat(v.半径());b.writeEnum(v.模式());b.writeVarInt(v.平移参照());},
            b->new 雾团快照(b.readVec3(),b.readFloat(),b.readEnum(操纵意图.方式.class),b.readVarInt()));

    public 移动表面 表面() {return new 移动表面(new 球形表面(位置,半径));}

    public void 移动至(Level 世界,雾团快照 新) {
        if(半径>0 && 新.半径>0 && !位置.equals(新.位置))
            表面().平移(世界,新.位置.subtract(位置),魔力表面::参与碰撞,新.平移参照);
    }

    public static final AttachmentSyncHandler<雾团快照> 同步=new AttachmentSyncHandler<>() {
        @Override public void write(RegistryFriendlyByteBuf buf,雾团快照 现,boolean 首次) {编码.encode(buf,现);}
        @Override public 雾团快照 read(IAttachmentHolder 来源,RegistryFriendlyByteBuf buf,雾团快照 旧) {
            var 新=编码.decode(buf);
            if(旧!=null && 来源 instanceof Entity e) 旧.移动至(e.level(),新);
            return 新;
        }
    };
}
