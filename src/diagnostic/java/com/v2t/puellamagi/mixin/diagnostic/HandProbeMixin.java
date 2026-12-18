package com.v2t.puellamagi.mixin.diagnostic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.diagnostic.FrameCapture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class HandProbeMixin {
    @Inject(method="renderArmWithItem",at=@At("HEAD"))
    private void before(LivingEntity e, ItemStack item, ItemDisplayContext mode, HumanoidArm arm, PoseStack pose,
                        MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (FrameCapture.current!=null) FrameCapture.current.handLayer(!item.isEmpty() && arm==e.getMainArm());
    }

    @Inject(method="renderArmWithItem",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void itemPose(LivingEntity e,ItemStack item,ItemDisplayContext mode,HumanoidArm arm,PoseStack pose,
                          MultiBufferSource buffers,int light,CallbackInfo ci) {
        if (FrameCapture.current!=null) FrameCapture.current.itemPose(arm,pose);
    }

    @Inject(method="renderArmWithItem",at=@At("RETURN"))
    private void after(CallbackInfo ci) {
        if (FrameCapture.current!=null) FrameCapture.current.handLayer(false);
    }
}
