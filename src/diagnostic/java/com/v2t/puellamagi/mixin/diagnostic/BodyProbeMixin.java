package com.v2t.puellamagi.mixin.diagnostic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.v2t.puellamagi.diagnostic.FrameCapture;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.class)
abstract class BodyProbeMixin {
    @Inject(method="compile", at=@At("HEAD"),cancellable=true)
    private void observe(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int color,CallbackInfo ci) {
        if (FrameCapture.current!=null && FrameCapture.current.excluded(this)) ci.cancel();
        else if (FrameCapture.current!=null) FrameCapture.current.part((ModelPart)(Object)this,pose.pose(),out);
    }
    @Inject(method="translateAndRotate", at=@At("RETURN"))
    private void attachment(PoseStack stack,CallbackInfo ci) {
        if (FrameCapture.current!=null) FrameCapture.current.anchor((ModelPart)(Object)this,stack);
    }
}
