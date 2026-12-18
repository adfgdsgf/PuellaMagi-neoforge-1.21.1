package com.v2t.puellamagi.mixin.destruction;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.v2t.puellamagi.system.destruction.破坏服务;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 只有真正恢复的生命值才参与修复，取消的治疗不会触发。 */
@Mixin(LivingEntity.class)
abstract class BodyRecoveryMixin {
    @Inject(method="setHealth",at=@At("HEAD"))
    private void puella$beforeHeal(float value,CallbackInfo ci,@Share("previous") LocalFloatRef previous) {
        previous.set(((LivingEntity)(Object)this).getHealth());
    }

    @Inject(method="setHealth",at=@At("RETURN"))
    private void puella$afterHeal(float value,CallbackInfo ci,@Share("previous") LocalFloatRef previous) {
        破坏服务.生命变化((LivingEntity)(Object)this,previous.get());
    }
}
