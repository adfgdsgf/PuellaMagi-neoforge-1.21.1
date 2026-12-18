// 文件路径: src/main/java/com/v2t/puellamagi/mixin/destruction/client/RemnantModelPartMixin.java

package com.v2t.puellamagi.mixin.destruction.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.v2t.puellamagi.client.destruction.残缺多边形;
import com.v2t.puellamagi.client.destruction.残缺渲染上下文;
import com.v2t.puellamagi.client.destruction.残缺顶点;
import com.v2t.puellamagi.client.destruction.残肢渲染上下文;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * ModelPart.compile 拦截——「每帧只搬不切」的渲染落地（客户端核心，重建步骤4）
 *
 * 一个注入点，服务两种接管，判定顺序固定：
 * 1. {@link 残肢渲染上下文} 残肢模式（正在把掉落件当模型画一遍并录像）：
 *    属于本掉落件的部件 → 输出【丢弃侧碎块】；其余部件 → 什么都不画。
 * 2. {@link 残缺渲染上下文} 活体模式（身上缺了一块的生物）：
 *    有定型网格的部件 → 输出【保留侧定型网格】；其余部件 → 原版照常。
 *
 * 为什么这样永不飘（设计 §5）：
 * compile 收到的 {@code pose} 是 MC 本帧给本部件算好的姿态矩阵（含父级累积 + 动画 + 摄像机）。
 * 我们只把【部件本地空间】的定型顶点乘上这个矩阵输出，绝不在这里做任何切割/几何换算——
 * 切割早在收到切面那一刻、在纯净部件本地空间做完了。动画/视角只通过"乘姿态矩阵"作用到
 * 已定型的网格上（与原版 cube 待遇完全一致），残缺自然随部件姿态被 MC 带动，永不重算 = 永不飘。
 *
 * 性能：HEAD 处两个快速短路——绝大多数实体两者都 false，立即返回，零额外开销。
 *
 * 坐标单位：定型顶点是【方块单位】（读取器已 /16），与 cube 顶点参与姿态矩阵时同一尺度。
 */
@Mixin(ModelPart.class)
public abstract class RemnantModelPartMixin {

    /**
     * 在 compile 入口拦截。
     *
     * 它是把本部件【自身 cubes】写进缓冲的私有方法（子部件由 render 递归各自 compile），
     * 故这里接管的粒度天然与"逐部件网格"对齐。
     */
    @Inject(
            method = "compile(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void puella$compileRemnant(PoseStack.Pose pose, VertexConsumer consumer,
                                       int packedLight, int packedOverlay,
                                       int packedColor,
                                       CallbackInfo ci) {
        ModelPart self = (ModelPart) (Object) this;

        // —— 残肢模式：整棵模型树只画属于这块残肢的碎块，其余一律不画 ——
        if (残肢渲染上下文.是否残肢模式()) {
            List<残缺多边形> 碎块 = 残肢渲染上下文.查碎块(self);
            if (碎块 != null && !碎块.isEmpty()) {
                // 开闸期间写入的顶点才被录像收下（渲染层里的手持物品/图标等不属于这块残肢）。
                残肢渲染上下文.开闸();
                try {
                    puella$输出网格(碎块, new PoseStack().last(), consumer, packedLight,
                            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, packedColor);
                } finally {
                    残肢渲染上下文.关闸();
                }
            }
            ci.cancel();
            return;
        }

        // —— 活体模式：有定型网格则输出它，取消原版绘制 ——
        if (!残缺渲染上下文.是否接管中()) {
            return;
        }
        残缺渲染上下文.记录部件(self, pose.pose());
        List<残缺多边形> 定型 = 残缺渲染上下文.查定型网格(self);
        if (定型 == null) {
            return; // 本部件未被任何切面改变 → 原版照常画。
        }
        // 定型为空 = 该部件整体被切落，也要取消原版绘制（应当消失）。
        if (!定型.isEmpty()) {
            puella$输出网格(定型, pose, consumer, packedLight, packedOverlay, packedColor);
        }
        ci.cancel();
    }

    /**
     * 把一组多边形写进 VertexConsumer。
     *
     * 与原版 cube 输出完全同一套路：顶点乘 {@code pose.pose()}（位置矩阵）、
     * 法线经 {@code pose.transformNormal()} 变换，逐 quad 提交（4 顶点；三角形用退化 quad）。
     */
    private static void puella$输出网格(List<残缺多边形> 网格, PoseStack.Pose pose,
                                        VertexConsumer consumer,
                                        int packedLight, int packedOverlay,
                                        int packedColor) {
        Matrix4f 位置矩阵 = pose.pose();
        Vector3f 法线 = new Vector3f();
        Vector4f 位置 = new Vector4f();

        for (残缺多边形 多边形 : 网格) {
            pose.transformNormal(多边形.法线, 法线);
            for (残缺顶点[] quad : 多边形.转换为Quad列表()) {
                for (残缺顶点 顶 : quad) {
                    位置矩阵.transform(位置.set(顶.x, 顶.y, 顶.z, 1.0f));
                    consumer.addVertex(位置.x, 位置.y, 位置.z, packedColor,
                            顶.u, 顶.v, packedOverlay, packedLight, 法线.x, 法线.y, 法线.z);
                }
            }
        }
    }
}
