package com.v2t.puellamagi.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.client.animation.切割死亡镜头;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class EyeViewMixin {
    /** 眼睛已随刚体转动，避免原版再次叠加倒地翻转。 */
    @Inject(method="bobHurt",at=@At("HEAD"),cancellable=true)
    private void puellamagi$eye(PoseStack stack,float partial,CallbackInfo ci) {
        if (切割死亡镜头.生效()) ci.cancel();
    }
}
