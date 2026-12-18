package com.v2t.puellamagi.mixin.destruction.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.v2t.puellamagi.system.destruction.切割结算;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 切面要命中实际步态。保留受击闪红、音效和真实位移，只跳过受击注入的虚假步速。 */
@Mixin(LivingEntity.class)
abstract class CutDamageAnimationMixin {
    @WrapWithCondition(method="handleEntityEvent",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;makePoofParticles()V"))
    private boolean puella$corpseParticles(LivingEntity entity) {
        return !com.v2t.puellamagi.client.destruction.身体落地.接管倒地(entity);
    }

    @WrapWithCondition(method="handleDamageEvent",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/WalkAnimationState;setSpeed(F)V"))
    private boolean puella$keepStride(WalkAnimationState walk, float speed, DamageSource source) {
        return !source.is(切割结算.类型);
    }
}
