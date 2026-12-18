package com.v2t.puellamagi.mixin.client;

import com.v2t.puellamagi.client.heartseed.飞行操纵;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class FlightTravelMixin {
    @Unique private boolean puellamagi$sprinting;

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void puellamagi$travel(Vec3 input, CallbackInfo ci) {
        if (!((Object)this instanceof LocalPlayer player)) return;
        if (!飞行操纵.接管(player)) {
            puellamagi$sprinting = false;
            return;
        }
        puellamagi$sprinting = 飞行操纵.移动(player, input, puellamagi$sprinting);
        ci.cancel();
    }
}
