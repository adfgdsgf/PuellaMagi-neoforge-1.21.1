package com.v2t.puellamagi.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.v2t.puellamagi.client.heartseed.飞行操纵;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
public abstract class FlightInputMixin {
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
