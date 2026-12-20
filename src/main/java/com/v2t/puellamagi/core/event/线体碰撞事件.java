package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.system.destruction.命中定位;
import com.v2t.puellamagi.常量;
import net.neoforged.fml.common.EventBusSubscriber;
import com.v2t.puellamagi.system.heartseed.weave.实线;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** 只有有明确传播路径的打击才进入线场。投射物在飞行中结算，不在受击事件里重复计算。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 线体碰撞事件 {
    private 线体碰撞事件() {}

    @SubscribeEvent
    public static void 离开(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel world && event.getEntity() instanceof ServerPlayer p)
            实线.离场(world,p);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void 近战(LivingIncomingDamageEvent event) {
        var target = event.getEntity();
        if (!(target.level() instanceof ServerLevel world) || !world.hasData(模组附件.在场丝线)) return;
        var source = event.getSource();
        // 刀面与线已经按真实接触结算，不能再从施术者眼位补做一次近战扫掠。
        if (source.is(com.v2t.puellamagi.system.destruction.切割结算.类型)) return;
        if (!(source.getDirectEntity() instanceof LivingEntity attacker) || attacker != source.getEntity()
                || attacker == target || source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_EXPLOSION)
                || source.is(DamageTypeTags.BYPASSES_ARMOR) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        float amount = event.getAmount();
        if (amount <= 0) return;
        var box = target.getBoundingBox();
        var start = attacker.getEyePosition();
        double radius = attacker.getBbWidth() * .25;
        if (radius <= 0) return;
        // 没有具体落点时，中心只给出方向。身体内部的挂线端不能抢在体表前承伤。
        var aim = 命中定位.落点(target,source).orElseGet(box::getCenter);
        var sweep = new 球体扫掠(start,aim,radius);
        var end = sweep.止于(box);
        if (start.distanceToSqr(end) == 0) return;
        var result = 实线.扫过(world,start,end,radius,amount);
        // 线外挡下的攻击没有打中身体，不写入目标的无敌帧。穿透后的伤害正常经过原版冷却。
        if (result.剩余() <= 0) event.setCanceled(true);
        else if (result.剩余() < amount) event.setAmount((float)result.剩余());
    }
}
