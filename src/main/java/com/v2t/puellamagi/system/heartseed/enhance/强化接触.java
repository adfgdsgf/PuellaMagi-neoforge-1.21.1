package com.v2t.puellamagi.system.heartseed.enhance;

import com.v2t.puellamagi.core.network.packets.s2c.受力显现包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.heartseed.enhance.强化分配.部位;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** 伤害已结算才反馈。投射物不把远处的命中计为手部施力。 */
@EventBusSubscriber(modid=常量.MOD_ID)
public final class 强化接触 {
    private 强化接触() {}

    @SubscribeEvent public static void 接触(LivingDamageEvent.Post 事件) {
        float 量=事件.getNewDamage();
        if(!(量>0)) return;
        var 源=事件.getSource();
        var 受方=事件.getEntity();
        if(受方 instanceof ServerPlayer p && p.hasData(模组附件.强化显现)) {
            if(!源.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) 基础技能.记录发力(p,部位.躯干);
            var 点=源.getSourcePosition();
            var 来向=点==null?Vec3.ZERO:点.subtract(p.getBoundingBox().getCenter()).normalize();
            网络工具.发送给追踪者和自己(p,new 受力显现包(p.getId(),false,量,来向));
        }
        if(源.getDirectEntity() instanceof ServerPlayer p && p!=受方 && p.hasData(模组附件.强化显现)) {
            基础技能.记录发力(p,部位.双臂);
            网络工具.发送给追踪者和自己(p,new 受力显现包(p.getId(),true,量,Vec3.ZERO));
        }
    }
}
