package com.v2t.puellamagi.system.transformation;

import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.常量;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 变身保护 {
    private static final AttributeModifier 悬浮 = new AttributeModifier(变身演出.id("transformation_hover"),
            -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private static boolean 生效(Player p) {
        return p.isAlive() && p.getData(ModCapabilities.变身能力).当前演出(p.level().getGameTime()) != null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 免伤(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player p && 生效(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Pre event) { 更新(event.getEntity()); }

    // 只移除自己加的瞬时属性，不覆盖飞行、无敌或其他模组的重力设置。
    public static void 更新(Player p) {
        var gravity = p.getAttribute(Attributes.GRAVITY);
        boolean active = 生效(p);
        if (gravity != null && !p.level().isClientSide) {
            if (active && !gravity.hasModifier(悬浮.id())) gravity.addTransientModifier(悬浮);
            if (!active && gravity.hasModifier(悬浮.id())) gravity.removeModifier(悬浮.id());
        }
        if (active) {
            p.resetFallDistance();
            if (p.getDeltaMovement().y < 0) p.setDeltaMovement(p.getDeltaMovement().with(net.minecraft.core.Direction.Axis.Y, 0));
        }
    }
}
