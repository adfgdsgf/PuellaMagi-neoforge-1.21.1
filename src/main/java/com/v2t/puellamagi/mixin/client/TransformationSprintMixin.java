package com.v2t.puellamagi.mixin.client;

import com.v2t.puellamagi.client.transformation.变身渲染;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class TransformationSprintMixin {
    @Inject(method = "spawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void puellamagi$skipAirborneDust(CallbackInfo ci) {
        if ((Object) this instanceof AbstractClientPlayer player && 变身渲染.悬浮疾跑(player)) ci.cancel();
    }
}
