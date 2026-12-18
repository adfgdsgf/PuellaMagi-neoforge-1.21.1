// 文件路径: src/main/java/com/v2t/puellamagi/mixin/destruction/client/RemnantLivingEntityRendererMixin.java

package com.v2t.puellamagi.mixin.destruction.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.v2t.puellamagi.client.destruction.身体落地;
import com.v2t.puellamagi.client.destruction.残缺渲染上下文;
import com.v2t.puellamagi.client.destruction.模型部件映射器;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * 实体渲染器桥接 Mixin（通用肢体破坏系统，渲染层步骤4）
 *
 * 职责单一——把"当前正在渲染哪个实体"这条信息，从渲染器传递给下游的 ModelPart.compile：
 * - render() 的 HEAD：此刻确知 entityId 与该实体的模型，调 {@link 残缺渲染上下文#进入}
 *   建立线程级上下文，等当前动画确定后再捕获几何。
 * - render() 的 RETURN：调 {@link 残缺渲染上下文#离开} 弹出上下文，恢复嵌套渲染外层环境。
 *
 * 为什么必须在这一层桥接（步骤4难点之一）：
 * ModelPart.compile 只认得自己这个部件实例，拿不到 entityId；且同种生物共享同一批 ModelPart，
 * 靠部件实例无法区分"僵尸A被切、僵尸B完好"。只有渲染器这一层握着真正的实体，故由它建立上下文。
 *
 * 本 Mixin 只做"拦截 + 转发"，不含任何业务逻辑（业务在 残缺渲染上下文 / 几何捕获器）。
 */
@Mixin(LivingEntityRenderer.class)
public abstract class RemnantLivingEntityRendererMixin {
    @com.llamalad7.mixinextras.injector.ModifyReturnValue(method="getOverlayCoords",at=@At("RETURN"))
    private static int puella$corpseColor(int overlay,LivingEntity entity) {
        return 身体落地.接管倒地(entity) ? net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY : overlay;
    }

    @ModifyExpressionValue(method="setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at=@At(value="FIELD",target="Lnet/minecraft/world/entity/LivingEntity;deathTime:I"))
    private int puella$physicalFall(int time,LivingEntity entity) {
        return time>0 && 身体落地.接管倒地(entity) ? 0 : time;
    }


    /**
     * 进入实体渲染：建立残缺渲染上下文（脏则在此切一次）。
     */
    @Inject(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void puella$进入残缺上下文(LivingEntity entity, float entityYaw, float partialTicks,
                                       PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                       CallbackInfo ci) {
        // A0 = render HEAD 时刻的矩阵（相机 ∘ 实体平移），供渲染器静态变换捕获；
        // partialTicks 与渲染器取身体偏航同一口径。
        // 参与渲染的模型（主模型 + 各叠加层模型）由 模型部件映射器 按渲染器统一枚举，
        // 本 Mixin 只做转发，不掌握模型知识。
        残缺渲染上下文.进入(entity, (LivingEntityRenderer<?, ?>) (Object) this,
                poseStack.last().pose(), partialTicks);
    }

    /**
     * renderToBuffer【调用点】注入：在 LivingEntityRenderer.render 内捕获 B（本帧完整模型矩阵）。
     *
     * 为什么用调用点而非 EntityModel 方法级注入：后者在本环境已两次静默失效
     * （类显示"已混入"、无报错、回调从不触发）；本类的 HEAD/RETURN 注入已被验证可靠。
     * render() 只调用一次主模型的 renderToBuffer（渲染层各走各的 render），序数唯一。
     */
    @Inject(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void puella$捕获B(LivingEntity entity, float entityYaw, float partialTicks,
                              PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                              CallbackInfo ci) {
        残缺渲染上下文.记录模型矩阵(poseStack);
    }

    /** layers 字段（protected final）的读取访问器：渲染层列表，切割需纳入其独立模型。 */
    @Accessor("layers")
    abstract List<RenderLayer<?, ?>> puella$getLayers();

    /**
     * 离开实体渲染：清空残缺渲染上下文。
     */
    @Inject(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"))
    private void puella$离开残缺上下文(LivingEntity entity, float entityYaw, float partialTicks,
                                       PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                       CallbackInfo ci) {
        残缺渲染上下文.离开();
    }
}
