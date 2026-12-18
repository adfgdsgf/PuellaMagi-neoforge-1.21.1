package com.v2t.puellamagi.mixin.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.v2t.puellamagi.foundation.client.render.界面纹理;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SimpleTexture.class)
abstract class GuiTextureMixin extends AbstractTexture {
    @Shadow @Final protected ResourceLocation location;

    @Inject(method = "doLoad", at = @At("RETURN"))
    private void puellamagi$filterGui(NativeImage image, boolean blur, boolean clamp, CallbackInfo ci) {
        if (blur && 界面纹理.匹配(location)) 界面纹理.上传完成(this,image.getWidth(),image.getHeight());
    }
}
