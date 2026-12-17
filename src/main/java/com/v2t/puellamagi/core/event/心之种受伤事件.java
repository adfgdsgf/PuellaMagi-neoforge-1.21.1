package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.system.heartseed.魔力身;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.常量;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;

@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class 心之种受伤事件 {
    private 心之种受伤事件() {}
    private static final TagKey<DamageType> 直击本相 = TagKey.create(Registries.DAMAGE_TYPE, 资源工具.本mod("hits_essence"));

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void 结算(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getNewDamage() <= 0 || !魔力身.生效中(p)) return;
        var source = event.getSource();
        boolean direct = source.is(直击本相) || source.is(DamageTypes.GENERIC_KILL);
        if (魔力身.受击(p, event.getNewDamage(), direct)) {
            event.setNewDamage(Math.max(event.getNewDamage(), p.getHealth()));
        }
    }

    @SubscribeEvent
    public static void 本相破碎(LivingUseTotemEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && 魔力身.本相已破碎(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void 阻止普通回血(LivingHealEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && 魔力身.生效中(p)) event.setCanceled(true);
    }
}
