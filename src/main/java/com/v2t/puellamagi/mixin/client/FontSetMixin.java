package com.v2t.puellamagi.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.v2t.puellamagi.foundation.client.ui.界面字体;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FontSet.class)
abstract class FontSetMixin {
    @WrapOperation(method = "stitch", at = @At(value = "NEW", target = "net/minecraft/client/gui/font/FontTexture"))
    private FontTexture puellamagi$fontAtlas(GlyphRenderTypes types, boolean colored, Operation<FontTexture> original) {
        return 界面字体.字库.equals(((FontSet)(Object)this).name())
                ? new 界面字体.字页(types, colored) : original.call(types, colored);
    }
}
