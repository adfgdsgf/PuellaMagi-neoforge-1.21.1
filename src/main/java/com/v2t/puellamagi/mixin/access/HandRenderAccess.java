package com.v2t.puellamagi.mixin.access;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ItemInHandRenderer.class)
public interface HandRenderAccess {
    @Invoker("renderPlayerArm")
    void puellamagi$renderArm(PoseStack pose, MultiBufferSource buffers, int light,
                              float equip, float swing, HumanoidArm arm);
}
