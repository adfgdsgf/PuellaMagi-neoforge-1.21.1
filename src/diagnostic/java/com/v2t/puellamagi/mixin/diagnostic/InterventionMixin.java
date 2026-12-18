package com.v2t.puellamagi.mixin.diagnostic;

import com.v2t.puellamagi.diagnostic.ActionTrace;
import com.v2t.puellamagi.diagnostic.Intervention;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 一次仅截断一个入口。保留原有 AI、速度、碰撞和伤害结算。 */
@Mixin(LivingEntity.class)
abstract class InterventionMixin {
    @Inject(method="swing(Lnet/minecraft/world/InteractionHand;Z)V",at=@At("HEAD"),cancellable=true)
    private void beforeSwing(InteractionHand hand,boolean broadcast,CallbackInfo ci) {
        if (ActionTrace.intercept(this,Intervention.NO_SWING,hand)) ci.cancel();
    }

    @Inject(method="startUsingItem",at=@At("HEAD"),cancellable=true)
    private void beforeUse(InteractionHand hand,CallbackInfo ci) {
        if (ActionTrace.intercept(this,Intervention.NO_USE,hand)) ci.cancel();
    }

    @Inject(method="jumpFromGround",at=@At("HEAD"),cancellable=true)
    private void beforeJump(CallbackInfo ci) {
        if (ActionTrace.intercept(this,Intervention.NO_JUMP)) ci.cancel();
    }

    @ModifyVariable(method="travel",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private Vec3 travelInput(Vec3 input) {
        return input.lengthSqr()>0 && ActionTrace.intercept(this,Intervention.NO_INPUT) ? Vec3.ZERO : input;
    }
}
