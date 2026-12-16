// 文件路径: src/main/java/com/v2t/puellamagi/client/slash/斩击波渲染器.java

package com.v2t.puellamagi.client.slash;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.system.ability.slash.斩击波实体;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/**
 * 斩击波渲染器（空渲染器）
 *
 * 为什么需要它：
 * 客户端一旦收到服务端生成的实体，就会去查找对应的 EntityRenderer。
 * 若不注册，{@link 斩击波实体} 在客户端生成时会因找不到渲染器而崩溃。
 *
 * 为什么是"空"的：
 * 斩击波默认不可见（决策：可见性走白名单机制，常态不渲染）。
 * 因此本渲染器刻意什么都不画——既满足"必须存在渲染器"的引擎约束，
 * 又满足"默认看不见"的设计。
 *
 * 后续步骤会在白名单可见性方案中，于此处或专门的可见性渲染层
 * 按观察者条件（释放者/六眼/适应等）决定是否绘制刀光，本类预留为接入点。
 */
public class 斩击波渲染器 extends EntityRenderer<斩击波实体> {

    public 斩击波渲染器(EntityRendererProvider.Context context) {
        super(context);
    }

    /**
     * 不绘制任何内容（默认不可见）。
     * 故意不调用 super.render，避免绘制原版的调试碰撞箱等。
     */
    @Override
    public void render(斩击波实体 entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        // 故意为空：斩击波默认不可见，可见性白名单在后续步骤实现。
    }

    /**
     * 贴图：实体不渲染，返回值不会被使用，给一个无意义的占位即可。
     */
    @Override
    public ResourceLocation getTextureLocation(斩击波实体 entity) {
        return ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png");
    }
}
