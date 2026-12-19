package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.空间参照;
import net.minecraft.network.codec.ByteBufCodecs;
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
public record 雾团快照(Vec3 位置,操纵意图.方式 模式,int 平移参照,造型姿态 姿态,球组 轮廓) {
    public 雾团快照(Vec3 位置,float 半径,操纵意图.方式 模式,int 平移参照) {
        this(位置,模式,平移参照,new 造型姿态(魔力造型.点(半径),造型姿态.正面,Vec3.ZERO),球组.单球(半径));
    }
    public float 半径() {return 模式==操纵意图.方式.收回 ? 0 : (float)姿态.形().半径();}

    public static boolean 牵引中(net.minecraft.world.entity.player.Player p) {
        return p!=null && p.getExistingData(com.v2t.puellamagi.core.registry.模组附件.魔力显现)
                .map(v->v.模式.接手中()).orElse(false);
    }

    public static final 雾团快照 空=new 雾团快照(Vec3.ZERO,(float)魔力造型.初始半径,操纵意图.方式.收回,移动表面.无参照);
    private static final StreamCodec<io.netty.buffer.ByteBuf,魔力造型> 图稿=ByteBufCodecs.fromCodec(魔力造型.编码);
    public static final StreamCodec<FriendlyByteBuf,雾团快照> 编码=StreamCodec.of(雾团快照::写入,b->读取(b,null));

    /** 只发送控制点与姿态，不传逐球碰撞数据。普通平移沿用旧帧展开结果。 */
    private static void 写入(FriendlyByteBuf b,雾团快照 v) {
        b.writeVec3(v.位置);
        b.writeEnum(v.模式);
        b.writeVarInt(v.平移参照);
        var 图=v.姿态;
        boolean 传统=图.equals(造型姿态.初始);
        b.writeBoolean(传统);
        if(传统) return;
        图稿.encode(b,图.形());
        b.writeFloat(图.系().偏航());
        b.writeFloat(图.系().俯仰());
        if(图.形().沿面()) {
            b.writeVec3(图.系().半轴());
            b.writeVec3(图.贴点());
        }
    }

    private static 雾团快照 读取(FriendlyByteBuf b,雾团快照 旧) {
        var 位置=b.readVec3();
        var 模式=b.readEnum(操纵意图.方式.class);
        int 参照=b.readVarInt();
        var 图=造型姿态.初始;
        if(!b.readBoolean()) {
            var 形=图稿.decode(b);
            float 偏航=b.readFloat(),俯仰=b.readFloat();
            var 轴=形.沿面()?b.readVec3():Vec3.ZERO;
            var 点=形.沿面()?b.readVec3():Vec3.ZERO;
            图=new 造型姿态(形,new 空间参照(Vec3.ZERO,轴,偏航,俯仰),点);
        }
        var 轮廓=旧!=null && 旧.姿态.equals(图) ? 旧.轮廓 : 图.展开();
        return new 雾团快照(位置,模式,参照,图,轮廓);
    }

    public 移动表面 表面() {return new 移动表面(位置,轮廓);}

    public void 移动至(Level 世界,雾团快照 新) {
        if(半径()>0 && 新.半径()>0 && !位置.equals(新.位置))
            表面().平移(世界,新.位置.subtract(位置),魔力表面::参与碰撞,新.平移参照);
    }

    public static final AttachmentSyncHandler<雾团快照> 同步=new AttachmentSyncHandler<>() {
        @Override public void write(RegistryFriendlyByteBuf buf,雾团快照 现,boolean 首次) {编码.encode(buf,现);}
        @Override public 雾团快照 read(IAttachmentHolder 来源,RegistryFriendlyByteBuf buf,雾团快照 旧) {
            var 新=读取(buf,旧);
            if(旧!=null && 来源 instanceof Entity e) 旧.移动至(e.level(),新);
            return 新;
        }
    };
}
