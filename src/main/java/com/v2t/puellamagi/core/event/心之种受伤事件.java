package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.foundation.physics.坠落制动;
import com.v2t.puellamagi.system.heartseed.魔力受身;
import com.v2t.puellamagi.system.heartseed.meditation.灵思;
import com.v2t.puellamagi.system.heartseed.魔力身;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;

@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class 心之种受伤事件 {
    private 心之种受伤事件() {}

    @SubscribeEvent public static void 资源耗尽(com.v2t.puellamagi.system.resource.资源耗尽事件 event) {
        if (event.资源.equals(com.v2t.puellamagi.system.resource.impl.魔力值.ID)) 魔力身.失去供能(event.玩家);
    }

    /** 在原版计算摔伤、播放受伤音效之前处理。保留其他来源的安全落差与地面缓冲。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void 落地(LivingFallEvent 事件) {
        if (!(事件.getEntity() instanceof ServerPlayer 玩家) || !玩家.isAlive() || 玩家.mayFly()
                || 事件.getDamageMultiplier() <= 0) return;
        // 原版安全落差允许负值。物理制动最多降至零，额外的伤害惩罚仍由原版结算。
        float 安全落差 = Math.max(0, (float)玩家.getAttributeValue(Attributes.SAFE_FALL_DISTANCE));
        if (事件.getDistance() <= 安全落差 || !Float.isFinite(事件.getDistance())
                || 玩家.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER) <= 0
                || 玩家.getType().is(EntityTypeTags.FALL_DAMAGE_IMMUNE)) return;
        魔力受身.落地(玩家, new 坠落制动(事件.getDistance(), 安全落差),
                剩余 -> 事件.setDistance((float)剩余));
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void 结算(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !魔力身.本相生效(p)) return;
        float incoming=event.getNewDamage()-p.getAbsorptionAmount();
        if (incoming>0 && 魔力身.受创后(p,incoming,event.getSource())<=0)
            event.setNewDamage(Math.max(event.getNewDamage(),p.getHealth()+p.getAbsorptionAmount()));
    }

    /** 吸收、护甲、事件取消均已结算，且此时原版尚未决定死亡。 */
    @SubscribeEvent
    public static void 本体实伤(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getNewDamage() <= 0) return;
        灵思.结束(p);
        if (魔力身.本相生效(p))
            魔力身.本体受击(p,event.getNewDamage(),event.getSource());
    }

    @SubscribeEvent
    public static void 本相破碎(LivingUseTotemEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && 魔力身.本相已破碎(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void 阻止普通回血(LivingHealEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && 魔力身.本相生效(p)) event.setCanceled(true);
    }
}
