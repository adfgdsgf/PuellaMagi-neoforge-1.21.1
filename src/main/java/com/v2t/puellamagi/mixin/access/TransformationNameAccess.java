package com.v2t.puellamagi.mixin.access;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntityRenderer.class)
public interface TransformationNameAccess {
    @Invoker("shouldShowName") boolean puellamagi$showName(Entity player);
    @Invoker("renderNameTag") void puellamagi$renderName(Entity player, Component name, PoseStack pose,
                                                         MultiBufferSource buffers, int light, float partial);
}
