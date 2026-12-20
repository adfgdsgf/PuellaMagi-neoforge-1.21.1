package com.v2t.puellamagi.client.heartseed;

import com.mojang.authlib.GameProfile;
import com.v2t.puellamagi.core.network.packets.s2c.造物显现包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;

/** 只供现有光绘和碰撞预测读取，绝不加入世界实体表、玩家列表或命中检测。 */
public final class 造物显示 {
    private 造物显示() {}
    public static void 接收(造物显现包 包) {
        var 世界=Minecraft.getInstance().level;
        if (世界==null || !世界.dimension().location().equals(包.维度())) return;
        var 表=世界.getData(模组附件.远处造物);
        if (包.空()) {
            var 旧=表.remove(包.编号());
            if (旧!=null) 旧.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            return;
        }
        var 人=表.computeIfAbsent(包.编号(),id -> new RemotePlayer(世界,new GameProfile(包.归属(),"[Construct]")));
        人.setPos(包.原点());
        人.setOldPosAndRot();
        人.setData(模组附件.个人魔力色,new 魔力底色(包.底色()));
        if (包.雾()!=null) 人.setData(模组附件.魔力显现,包.雾()); else 人.removeData(模组附件.魔力显现);
        if (包.线()!=null) 人.setData(模组附件.丝线显现,包.线()); else 人.removeData(模组附件.丝线显现);
        if (包.尾()!=null) 人.setData(模组附件.连线悬丝,包.尾()); else 人.removeData(模组附件.连线悬丝);
    }
}
