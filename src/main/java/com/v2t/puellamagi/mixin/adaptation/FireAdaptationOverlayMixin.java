package com.v2t.puellamagi.mixin.adaptation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.client.adaptation.客户端火焰遮罩缓存;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 仅取消火焰屏幕遮罩，不改变实体着火状态或其他屏幕效果。 */
@Mixin(ScreenEffectRenderer.class)
public abstract class FireAdaptationOverlayMixin {
    @Inject(method = "renderFire", at = @At("HEAD"), cancellable = true, require = 1)
    private static void puellamagi$hideFireOverlay(Minecraft minecraft, PoseStack poseStack, CallbackInfo ci) {
        if (客户端火焰遮罩缓存.是否隐藏()) ci.cancel();
    }
}
