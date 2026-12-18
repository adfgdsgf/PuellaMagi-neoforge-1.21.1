package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.system.heartseed.meditation.灵思;
import com.v2t.puellamagi.system.heartseed.魔力身;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerPlayer;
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
