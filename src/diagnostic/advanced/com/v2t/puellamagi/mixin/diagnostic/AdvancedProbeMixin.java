package com.v2t.puellamagi.mixin.diagnostic;

import com.github.L_Ender.lionfishapi.client.model.tools.AdvancedModelBox;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.v2t.puellamagi.diagnostic.FrameCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lionfish 仅转换绘制输入。复用同一组匿名采样、判定和遮挡逻辑。 */
@Mixin(value=AdvancedModelBox.class,remap=false)
abstract class AdvancedProbeMixin {
    @Inject(method="doRender",at=@At("HEAD"),cancellable=true)
    private void geometry(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int color,CallbackInfo ci) {
        var capture=FrameCapture.current;
        if (capture==null) return;
        if (capture.excluded(this)) {
            ci.cancel();
            return;
        }
        var part=(AdvancedModelBox)(Object)this;
        capture.geometry(part,pose.pose(),out,part.cubeList.stream().map(c->
                new FrameCapture.Bounds(c.posX1,c.posY1,c.posZ1,c.posX2,c.posY2,c.posZ2)).toList());
    }
}
