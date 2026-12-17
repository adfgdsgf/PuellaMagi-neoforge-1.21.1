package com.v2t.puellamagi.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.client.heartseed.前臂缠丝;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 手臂和袖子已提交，此时仍在同一手部投影与深度空间内。 */
@Mixin(PlayerRenderer.class)
abstract class ThreadArmMixin {
    @Inject(method = "renderHand", at = @At("TAIL"))
    private void puellamagi$thread(PoseStack pose, MultiBufferSource buffers, int light,
                                  AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        var model = ((PlayerRenderer) (Object) this).getModel();
        前臂缠丝.原版(player, arm == model.leftArm, arm, pose, buffers);
    }
}
