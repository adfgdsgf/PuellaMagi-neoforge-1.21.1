package com.v2t.puellamagi.mixin.physics;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.v2t.puellamagi.foundation.world.持续伤害;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** BYPASSES_COOLDOWN 跳过了检查，原版仍会写回两个字段。只隔离本次写入，保留嵌套攻击的结果。 */
@Mixin(LivingEntity.class)
abstract class ContinuousDamageMixin {
    @WrapWithCondition(method="hurt",at=@At(value="FIELD",opcode=Opcodes.PUTFIELD,
            target="Lnet/minecraft/world/entity/LivingEntity;invulnerableTime:I"))
    private boolean puellamagi$writeInvulnerability(LivingEntity target,int ticks,DamageSource source,float amount) {
        return !(source instanceof 持续伤害);
    }

    @WrapWithCondition(method="hurt",at=@At(value="FIELD",opcode=Opcodes.PUTFIELD,
            target="Lnet/minecraft/world/entity/LivingEntity;lastHurt:F"))
    private boolean puellamagi$writeLastHit(LivingEntity target,float value,DamageSource source,float amount) {
        return !(source instanceof 持续伤害);
    }
}
