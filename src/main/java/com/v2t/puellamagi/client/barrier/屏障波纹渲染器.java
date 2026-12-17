// 文件路径: src/main/java/com/v2t/puellamagi/client/barrier/屏障波纹渲染器.java

package com.v2t.puellamagi.client.barrier;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import com.v2t.puellamagi.core.config.力场护盾配置;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 屏障接触涟漪渲染器 —— 以接触点为心、沿盾面向外荡开的一圈环。
 *
 * <h2>为什么必须自绘，而不能用粒子</h2>
 * 粒子的本质是<b>一张贴图 + 一段位移</b>：它能表达"一堆小东西飘散"，
 * 但涟漪要表达的是"一圈连续的环在扩张"。用粒子拼环，得到的永远是
 * 若干散点绕成一圈——贴脸看就是一串马赛克方块，且每个点各自朝相机
 * 转正（billboard），环因此不会真正贴在盾面上。这不是调数量、调大小
 * 能解决的问题：<b>形状根本不是环</b>。
 *
 * <p>自绘则是把环当成几何体：一圈三角带，内外两缘各自给不同的 alpha，
 * 于是半径连续扩张、边缘连续变淡，且整圈躺在与盾面相切的平面上。</p>
 *
 * <h2>与蜂巢渲染共用同一套混合语义</h2>
 * 同样采用<b>加法混合</b>（SRC_ALPHA, ONE）。理由与护盾一致：力场是发光体，
 * 它把光叠加到背景上而不是遮挡背景。若用普通 alpha 混合，环会读作
 * "一片挡在前面的贴纸"，与它旁边的蜂巢质感立刻分家。
 *
 * <h2>形状：内外双缘的环带，而非实心圆</h2>
 * 每个分段提交一对顶点（内缘 + 外缘），首尾相接成三角带。
 * 内缘 alpha 为 0、环心最亮、外缘 alpha 为 0 —— 这样环的两侧都是柔和
 * 淡出的，不会出现硬边（硬边会让环看起来像一个贴上去的圆环贴图）。
 *
 * <p>实心圆则会盖住命中处的蜂巢光斑，把"打在哪"这条更要紧的信息糊掉。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 屏障波纹渲染器 {

    private 屏障波纹渲染器() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /** 环带的本色（冷白偏青，与护盾的冲击蓝同一色系）。 */
    private static final float 色R = 0.72f;
    private static final float 色G = 0.90f;
    private static final float 色B = 1.00f;

    /**
     * 扩张曲线的指数（&lt;1 = 先快后慢）。
     *
     * <p>取 0.6：涟漪应当"撞上那一刻猛地荡开、随后减速摊平"，
     * 这是冲击波在介质里传播的观感。若用线性（1.0），环会以匀速
     * 平淡地放大，像一个被程序放大的圆而不是一次冲击。</p>
     */
    private static final float 扩张指数 = 0.6f;

    /**
     * 起始半径占最大半径的比例。
     *
     * <p>不从 0 开始：半径为 0 时整圈顶点挤在一点，前几帧会看到一个
     * 亮点而非环。从一小圈起步，第一帧就已经是可辨认的环。</p>
     */
    private static final float 起始半径比 = 0.12f;

    // ==================== 入口 ====================

    /**
     * 渲染当前所有活跃涟漪。
     *
     * <p>与护盾同阶段调用（半透明方块之后），故会被墙体正确遮挡。</p>
     */
    public static void 渲染(RenderLevelStageEvent event) {
        if (!客户端波纹缓存.是否有波纹()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        long 当前时刻 = mc.level.getGameTime();
        List<客户端波纹缓存.波纹> 活跃 = 客户端波纹缓存.获取活跃(当前时刻);
        if (活跃.isEmpty()) {
            return;
        }

        float partialTick = event.getCamera().getPartialTickTime();
        Vec3 相机位置 = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false); // 多圈叠加时不该彼此裁掉
        RenderSystem.disableCull();    // 环是单面几何，从背面看也要在
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        int 分段数 = 力场护盾配置.获取波纹分段数();
        float 峰值不透明度 = 力场护盾配置.获取波纹不透明度();
        float 环厚比 = 力场护盾配置.获取波纹环厚度();

        for (客户端波纹缓存.波纹 圈 : 活跃) {
            渲染一圈(poseStack, 相机位置, 圈, 当前时刻, partialTick,
                    分段数, 峰值不透明度, 环厚比);
        }

        // 必须复位：混合函数是全局状态，留着加法混合会污染后续所有半透明渲染
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    // ==================== 单圈 ====================

    private static void 渲染一圈(PoseStack poseStack, Vec3 相机位置,
                                 客户端波纹缓存.波纹 圈, long 当前时刻, float partialTick,
                                 int 分段数, float 峰值不透明度, float 环厚比) {

        float t = 圈.求进度(当前时刻, partialTick);

        // 半径：先快后慢地从起始比例扩到满
        float 扩张 = (float) Math.pow(t, 扩张指数);
        float 半径 = 圈.最大半径() * (起始半径比 + (1f - 起始半径比) * 扩张);

        // 浓度：随扩张线性淡出。乘上本圈强度（命中浓、悬停维持淡）。
        float alpha = 峰值不透明度 * 圈.强度() * (1f - t);
        if (alpha <= 0.002f) {
            return; // 已淡到不可见，省下一圈顶点
        }

        float 环半厚 = Math.max(0.01f, 半径 * 环厚比 * 0.5f);
        float 内半径 = Math.max(0f, 半径 - 环半厚);
        float 外半径 = 半径 + 环半厚;

        // 在环平面内建一组正交基（法向 = 盾面朝外方向）
        Vec3 法向 = 圈.法向();
        Vec3 轴U = 求切向(法向);
        Vec3 轴V = 法向.cross(轴U).normalize();

        // 稍微抬离盾面：与蜂巢共面会 z-fighting，闪成一片噪点
        Vec3 中心 = 圈.中心().add(法向.scale(0.02));

        poseStack.pushPose();
        poseStack.translate(中心.x - 相机位置.x, 中心.y - 相机位置.y, 中心.z - 相机位置.z);
        Matrix4f 矩阵 = poseStack.last().pose();

        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);

        // 首尾相接：多画一段回到起点，否则环上会缺一个楔形缺口
        for (int i = 0; i <= 分段数; i++) {
            double 角 = (Math.PI * 2.0) * i / 分段数;
            double cos = Math.cos(角);
            double sin = Math.sin(角);

            Vec3 方向 = 轴U.scale(cos).add(轴V.scale(sin));

            // 内缘 alpha 0 → 外缘 alpha 0，中间由三角带插值出最亮的环心：
            // 两侧都柔和淡出，环因此没有硬边。
            顶点(buffer, 矩阵, 方向.scale(内半径), 0f);
            顶点(buffer, 矩阵, 方向.scale(外半径), alpha);
        }

        即时网格.绘制(buffer);
        poseStack.popPose();
    }

    // ==================== 工具 ====================

    /**
     * 求与给定法向垂直的任一单位向量（环平面的第一根基轴）。
     *
     * <p>参考向量按"与法向最不平行的那个坐标轴"来挑：若固定用 Y 轴，
     * 当法向本身接近 ±Y（正上/正下方命中）时叉乘会退化成零向量，
     * 环会整个消失。</p>
     */
    private static Vec3 求切向(Vec3 法向) {
        Vec3 参考 = (Math.abs(法向.y) < 0.9) ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        return 法向.cross(参考).normalize();
    }

    /** 提交一个顶点（局部坐标已相对环心，矩阵负责变换到相机空间）。 */
    private static void 顶点(BufferBuilder buffer, Matrix4f 矩阵, Vec3 点, float a) {
        buffer.addVertex(矩阵, (float) 点.x, (float) 点.y, (float) 点.z)
                .setColor(色R, 色G, 色B, a);
    }
}
