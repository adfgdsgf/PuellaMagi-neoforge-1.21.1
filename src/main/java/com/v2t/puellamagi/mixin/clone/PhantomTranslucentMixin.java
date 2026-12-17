package com.v2t.puellamagi.mixin.clone;

import com.v2t.puellamagi.client.clone.分身实体;
import com.v2t.puellamagi.foundation.client.render.半透明缓冲包装;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** 在原版、变身及其他模型渲染分流之前统一处理虚影透明度。 */
@Mixin(EntityRenderDispatcher.class)
public class PhantomTranslucentMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true)
    private MultiBufferSource puellamagi$wrapBufferForPhantom(MultiBufferSource buffers, Entity entity) {
        return entity instanceof 分身实体 mirror && mirror.是否虚影()
                ? new 半透明缓冲包装(buffers, 分身实体.虚影透明度) : buffers;
    }
}
