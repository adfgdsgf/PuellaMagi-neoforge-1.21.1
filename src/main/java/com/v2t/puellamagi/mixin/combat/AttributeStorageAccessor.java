package com.v2t.puellamagi.mixin.combat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.Map;

@Mixin(AttributeInstance.class)
public interface AttributeStorageAccessor {
    @Accessor("permanentModifiers") Map<ResourceLocation,AttributeModifier> puellamagi$permanent();
}
