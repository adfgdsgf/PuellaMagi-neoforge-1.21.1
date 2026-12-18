package com.v2t.puellamagi.mixin.client;

import com.v2t.puellamagi.client.animation.手臂动画;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;

/** 只叠加世界中的玩家模型，第一人称 renderHand 另有自己的矩阵。 */
@Mixin(LivingEntityRenderer.class)
abstract class GestureModelMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private void puellamagi$pose(LivingEntity actor, float rotation, float partial, PoseStack stack,
                                   MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (((LivingEntityRenderer<?, ?>)(Object)this).getModel() instanceof PlayerModel<?> model)
            手臂动画.原版(actor, model, net.minecraft.util.Mth.wrapDegrees(actor.getViewYRot(partial) - actor.yBodyRot), actor.getViewXRot(partial));
    }
}
