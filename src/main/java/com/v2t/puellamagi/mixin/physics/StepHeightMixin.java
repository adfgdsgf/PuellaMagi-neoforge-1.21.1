package com.v2t.puellamagi.mixin.physics;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class StepHeightMixin {
    @ModifyReturnValue(method = "maxUpStep", at = @At("RETURN"))
    private float puella$step(float original) {
        if (original >= 1 || !((Object)this instanceof Player p) || !p.hasData(模组附件.强化显现)) return original;
        return p.getData(模组附件.强化显现).跨步高度(original);
    }
}
