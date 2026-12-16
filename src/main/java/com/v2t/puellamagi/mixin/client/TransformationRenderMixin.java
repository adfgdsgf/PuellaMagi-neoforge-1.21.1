package com.v2t.puellamagi.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.client.transformation.变身渲染;
import com.v2t.puellamagi.mixin.access.TransformationNameAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 只替换模型调用，保留调度器的阴影、着火、碰撞箱及普通玩家的渲染链。 */
@Mixin(value=EntityRenderDispatcher.class, priority=900)
public abstract class TransformationRenderMixin {
    @WrapWithCondition(method="render", at=@At(value="INVOKE",target=
            "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private boolean puellamagi$appearance(EntityRenderer<?> renderer, Entity entity, float yaw, float partial,
                                          PoseStack stack, MultiBufferSource buffers, int light) {
        if (!(entity instanceof AbstractClientPlayer p) || !变身渲染.render(p,partial,stack,buffers,light)) return true;
        var access=(TransformationNameAccess) renderer;
        if (access.puellamagi$showName(p))
            access.puellamagi$renderName(p,p.getDisplayName(),stack,buffers,light,partial);
        return false;
    }
}
