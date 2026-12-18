package com.v2t.puellamagi.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.v2t.puellamagi.client.heartseed.飞行操纵;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
public abstract class FlightInputMixin {
    // 只把原版前向输入推广到空间移动。按键、双击、疾跑保持与中断都由 LocalPlayer 判定。
    @ModifyExpressionValue(method = "hasEnoughImpulseToStartSprinting", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/player/Input;forwardImpulse:F"))
    private float puellamagi$sprintImpulse(float forward) {
        var player = (LocalPlayer)(Object)this;
        return 飞行操纵.接管(player) ? 飞行操纵.输入幅度(player.input) : forward;
    }

    @ModifyExpressionValue(method = {"aiStep", "hasEnoughImpulseToStartSprinting"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/Input;hasForwardImpulse()Z"))
    private boolean puellamagi$hasMovement(boolean forward) {
        var player = (LocalPlayer)(Object)this;
        return forward || (飞行操纵.接管(player) && 飞行操纵.输入幅度(player.input) > 0);
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"))
    private float puellamagi$verticalInput(float speed) {
        return 飞行操纵.接管((LocalPlayer)(Object)this) ? 0 : speed;
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;isAlwaysFlying()Z"))
    private boolean puellamagi$keepFlight(boolean original) {
        return original || 飞行操纵.接管((LocalPlayer)(Object)this);
    }
}
