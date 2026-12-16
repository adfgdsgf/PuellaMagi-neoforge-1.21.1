// 文件路径: src/main/java/com/v2t/puellamagi/client/slash/斩击拖影渲染器.java

package com.v2t.puellamagi.client.slash;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.v2t.puellamagi.client.render.即时网格;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 斩击准星轨迹渲染器（客户端）
 *
 * 按住技能键时，在玩家前方3格处画出准星扫过的轨迹线
 * 每渲染帧直接从玩家的面朝方向采样（和准星渲染完全同步）
 *
 * 颜色含义：
 * - 淡蓝色线 = 准星正常移动（甩动触发器认为速度不够）
 * - 亮白色线 = 准星快速移动（甩动触发器会检测为甩动）
 *
 * 注意：轨迹数据在渲染帧采样（和准星同步），
 * 甩动触发器在游戏帧采样（逻辑检测），两者独立
 */
@OnlyIn(Dist.CLIENT)
public final class 斩击拖影渲染器 {
    private 斩击拖影渲染器() {}

    // ==================== 轨迹数据 ====================

    private static final List<轨迹点> 轨迹列表 = new ArrayList<>();

    /** 上一帧的面朝方向（用于计算速度） */
    private static Vec3 上次方向 = null;

    // ==================== 可调参数 ====================

    /** 每个轨迹点的存活帧数（60帧约1秒） */
    private static final int 轨迹寿命 = 40;

    /** 轨迹点距离玩家眼睛的距离（格） */
    private static final float 轨迹距离 = 3.0f;

    // ==================== 渲染帧采样 ====================

    /**
     * 每渲染帧调用（RenderFrameEvent.Pre）
     * 直接从玩家面朝方向采样，和准星渲染完全同步
     */
    public static void onRenderTick() {
        // 先衰减现有轨迹
        衰减轨迹();

        if (!甩动触发器.是否激活()) {
            上次方向 = null;
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;

        // 使用partialTick获取插值后的面朝方向（和渲染用的完全一致）
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 眼睛位置 = mc.player.getEyePosition(partialTick);
        Vec3 面朝方向 = mc.player.getViewVector(partialTick);

        // 计算轨迹点的世界坐标
        Vec3 轨迹位置 = 眼睛位置.add(面朝方向.scale(轨迹距离));

        // 计算与上一帧的角度变化（用于颜色区分）
        float 速度 = 0f;
        if (上次方向 != null) {
            // 用方向向量的角度差估算速度（弧度 → 角度/帧 → 角度/tick）
            double dot = 面朝方向.dot(上次方向);
            dot = Math.max(-1.0, Math.min(1.0, dot));
            float 弧度差 = (float) Math.acos(dot);
            // 渲染帧到游戏tick的换算：大约3帧=1tick
            速度 = (float) Math.toDegrees(弧度差) * 3.0f;
        }
        上次方向 = 面朝方向;

        轨迹列表.add(new 轨迹点(轨迹位置, 轨迹寿命, 速度));
    }

    /**
     * 甩动触发器推送数据
     * 甩动触发器现在也在渲染帧采样，所以数据完全一致
     */
    public static void 推送数据(float deltaYaw, float deltaPitch, float 速度) {
        // 和甩动触发器在同一帧采样，直接用面朝方向记录世界坐标
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 眼睛位置 = mc.player.getEyePosition(partialTick);
        Vec3 面朝方向 = mc.player.getViewVector(partialTick);
        Vec3 轨迹位置 = 眼睛位置.add(面朝方向.scale(轨迹距离));

        轨迹列表.add(new 轨迹点(轨迹位置, 轨迹寿命, 速度));
    }

    public static void 重置起点() {
        上次方向 = null;
    }

    /**
     * 在世界中渲染轨迹线
     * 在RenderLevelStageEvent（AFTER_TRANSLUCENT_BLOCKS阶段）中调用
     */
    public static void renderInWorld(RenderLevelStageEvent event) {
        if (轨迹列表.size() < 2) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        Vec3 相机位置 = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();

        poseStack.pushPose();
        poseStack.translate(-相机位置.x, -相机位置.y, -相机位置.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.lineWidth(6.0f);

        Matrix4f matrix = poseStack.last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);

        for (int i = 0; i < 轨迹列表.size() - 1; i++) {
            轨迹点 当前 = 轨迹列表.get(i);
            轨迹点 下一个 = 轨迹列表.get(i + 1);

            float 透明度当前 = (float) 当前.剩余寿命 / 轨迹寿命;
            float 透明度下一 = (float) 下一个.剩余寿命 / 轨迹寿命;

            // 高速=亮白色，低速=淡蓝色
            float r当前 = 当前.速度 >= 甩动触发器.获取速度阈值() ? 1.0f : 0.4f;
            float g当前 = 当前.速度 >= 甩动触发器.获取速度阈值() ? 1.0f : 0.7f;
            float b当前 = 1.0f;

            float r下一 = 下一个.速度 >= 甩动触发器.获取速度阈值() ? 1.0f : 0.4f;
            float g下一 = 下一个.速度 >= 甩动触发器.获取速度阈值() ? 1.0f : 0.7f;
            float b下一 = 1.0f;

            buffer.addVertex(matrix, (float) 当前.位置.x, (float) 当前.位置.y, (float) 当前.位置.z)
                    .setColor(r当前, g当前, b当前, 透明度当前 * 0.9f);
            buffer.addVertex(matrix, (float) 下一个.位置.x, (float) 下一个.位置.y, (float) 下一个.位置.z)
                    .setColor(r下一, g下一, b下一, 透明度下一 * 0.9f);
        }

        即时网格.绘制(buffer);

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        RenderSystem.lineWidth(1.0f);

        poseStack.popPose();
    }

    /**
     * 清除所有轨迹
     */
    public static void 清除全部() {
        轨迹列表.clear();
        上次方向 = null;
    }

    // ==================== 内部方法 ====================

    private static void 衰减轨迹() {
        Iterator<轨迹点> it = 轨迹列表.iterator();
        while (it.hasNext()) {
            轨迹点 点 = it.next();
            点.剩余寿命--;
            if (点.剩余寿命 <= 0) {
                it.remove();
            }
        }

        while (轨迹列表.size() > 300) {
            轨迹列表.remove(0);
        }
    }

    // ==================== 内部类 ====================

    private static class 轨迹点 {
        final Vec3 位置;
        int 剩余寿命;
        final float 速度;

        轨迹点(Vec3 位置, int 寿命, float 速度) {
            this.位置 = 位置;
            this.剩余寿命 = 寿命;
            this.速度 = 速度;
        }
    }
}
