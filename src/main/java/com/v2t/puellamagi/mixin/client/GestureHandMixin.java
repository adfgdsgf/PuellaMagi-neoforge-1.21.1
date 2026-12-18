package com.v2t.puellamagi.mixin.client;

import com.v2t.puellamagi.client.animation.手臂动画;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** 事件接管或回落原版只会绘制其中一路。两路都从原始矩阵开始。 */
@Mixin(ItemInHandRenderer.class)
abstract class GestureHandMixin {
    @ModifyArgs(method = "renderHandsWithItems", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;renderSpecificFirstPersonHand(Lnet/minecraft/world/InteractionHand;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IFFFFLnet/minecraft/world/item/ItemStack;)Z"))
    private void puellamagi$customHand(Args args) {
        args.set(1, 手臂动画.近景(args.get(0), args.get(1)));
    }

    @ModifyArgs(method = "renderHandsWithItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void puellamagi$vanillaHand(Args args) {
        args.set(7, 手臂动画.近景(args.get(3), args.get(7)));
    }
}
