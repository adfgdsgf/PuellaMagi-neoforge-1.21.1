package com.v2t.puellamagi.mixin.combat;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface EquippedHandsAccessor {
    @Invoker("getLastHandItem") ItemStack puellamagi$appliedHand(EquipmentSlot slot);
}
