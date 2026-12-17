package com.v2t.puellamagi.client.phantom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.foundation.client.render.透明度覆盖顶点消费者;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.Map;

/**
 * 命运方块虚影渲染器 —— 把"已作废的命运态方块"画成半透明，且<b>不进世界</b>
 *
 * <h3>为什么必须是纯渲染</h3>
 * <p>虚影方块只是"给时删者看的一段已作废剧情"，它在真实线里并不存在。
 * 若真写进客户端世界（{@code level.setBlock}），会立刻产生一串错误后果：
 * 玩家可能正站在那个位置被顶飞、破坏它会发包、光照与邻居更新被牵动、
 * 还得在时删结束时逐个撤销——那正是此前"做了再撤销"补丁循环的老路。
 * 故这里只在渲染阶段绘制模型，世界数据结构<b>一个字节都不碰</b>：
 * 摸不到、挡不住、不挡光、结束即消失、无需任何撤销。</p>
 *
 * <h3>透明度怎么来的</h3>
 * <p>方块的渲染类型由方块自身决定（石头 solid / 玻璃 translucent），无法整体调 alpha。
 * 故用 {@link 透明度覆盖顶点消费者} 包住缓冲区，在顶点层把 alpha 换掉——
 * 任何方块（含 mod 方块）都自动适用，不需要为每种方块配半透明变体。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 命运方块虚影渲染器 {

    /** 虚影方块的不透明度（0=全透明，1=不透明） */
    private static final float 虚影不透明度 = 0.45f;

    private 命运方块虚影渲染器() {}

    /**
     * 在世界中绘制全部虚影方块。
     *
     * <p>挂在 {@code AFTER_TRANSLUCENT_BLOCKS} 阶段：此时不透明方块已画完、深度缓冲就绪，
     * 半透明内容在此叠加才能正确被真实方块遮挡（否则会穿墙可见）。</p>
     *
     * @param event Forge 世界渲染阶段事件（提供相机与 PoseStack）
     */
    public static void 渲染(RenderLevelStageEvent event) {
        if (!客户端命运虚影缓存.是否活跃()) return;

        Map<BlockPos, BlockState> 虚影表 = 客户端命运虚影缓存.获取虚影方块表();
        if (虚影表.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Vec3 相机位置 = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource 缓冲源 = mc.renderBuffers().bufferSource();

        // 半透明渲染类型 + alpha 覆盖：任何方块都能变虚影，无需逐类型配材质
        var 原始缓冲 = 缓冲源.getBuffer(RenderType.translucent());
        var 虚影缓冲 = new 透明度覆盖顶点消费者(原始缓冲, 虚影不透明度);

        for (Map.Entry<BlockPos, BlockState> entry : 虚影表.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState 命运态 = entry.getValue();

            poseStack.pushPose();
            // 世界坐标 → 相机相对坐标（世界渲染的标准做法）
            poseStack.translate(
                    pos.getX() - 相机位置.x,
                    pos.getY() - 相机位置.y,
                    pos.getZ() - 相机位置.z);

            // 满亮度渲染：虚影不参与世界光照（它不在世界里，没有真实光照可查），
            // 且"自带微光"更符合"这是一段幻影"的观感。
            mc.getBlockRenderer().renderSingleBlock(
                    命运态, poseStack, 缓冲源包装(虚影缓冲),
                    LightTexture.pack(15, 15), OverlayTexture.NO_OVERLAY);

            poseStack.popPose();
        }

        缓冲源.endBatch(RenderType.translucent());
    }

    /**
     * 把单个顶点消费者包成 MultiBufferSource
     *
     * <p>{@code renderSingleBlock} 要的是 MultiBufferSource（它自己按方块决定渲染类型），
     * 而我们要强制所有方块都走同一个半透明缓冲 → 返回恒定同一个消费者，
     * 从而忽略方块自身的渲染类型选择。</p>
     */
    private static MultiBufferSource 缓冲源包装(com.mojang.blaze3d.vertex.VertexConsumer 消费者) {
        return renderType -> 消费者;
    }
}
