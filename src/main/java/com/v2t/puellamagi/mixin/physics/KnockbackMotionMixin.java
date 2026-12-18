package com.v2t.puellamagi.mixin.physics;

import com.v2t.puellamagi.system.heartseed.魔力受身;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** 读取原版击退抗性、事件和地面抬升结算后的速度，保留原版写入及同步流程。 */
@Mixin(LivingEntity.class)
abstract class KnockbackMotionMixin {
    @ModifyArgs(method = "knockback", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(DDD)V"))
    private void puellamagi$stabilize(Args args) {
        if ((Object)this instanceof ServerPlayer player)
            魔力受身.受击(player, new Vec3(args.get(0), args.get(1), args.get(2)), v -> args.setAll(v.x, v.y, v.z));
    }
}
