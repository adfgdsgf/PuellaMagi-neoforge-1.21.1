package com.v2t.puellamagi.mixin.access;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.function.Function;

@Mixin(Font.class)
public interface FontAccessor {
    @Accessor("fonts")
    Function<ResourceLocation, FontSet> puellamagi$getFonts();
}
