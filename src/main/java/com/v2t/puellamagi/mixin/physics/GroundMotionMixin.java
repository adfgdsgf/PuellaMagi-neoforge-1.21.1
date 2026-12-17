package com.v2t.puellamagi.mixin.physics;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.v2t.puellamagi.foundation.world.撞击场;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 沿用 travel 在移动前选定的地面与摩擦系数。只处理正常地面移动分支。 */
@Mixin(LivingEntity.class)
public abstract class GroundMotionMixin {
    @WrapOperation(method = "travel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;handleRelativeFrictionAndCalculateMovement(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 puellamagi$groundMotion(LivingEntity body, Vec3 input, float slip, Operation<Vec3> move) {
        boolean grounded = body.onGround();
        var velocity = move.call(body,input,slip);
        return grounded ? 撞击场.地面移动(body,velocity,slip) : velocity;
    }
}
