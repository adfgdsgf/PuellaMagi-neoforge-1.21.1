package com.v2t.puellamagi.client.input.gesture;

import com.v2t.puellamagi.foundation.input.指向移动;
import com.v2t.puellamagi.foundation.input.划动;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.Util;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** 与识别器共用一次采样，按时间衰减，静止时不堆叠顶点。 */
public final class 划动拖影 {
    private 划动拖影() {}
    private static final int 寿命毫秒 = 480;
    private static final int 高亮速度 = 90;
    private static final List<轨迹点> 轨迹列表 = new ArrayList<>();
    private record 轨迹点(Vec3 位置, long 时间, double 速度) {
        float 透明度(long now) { return 1 - (float) (now - 时间) / 寿命毫秒; }
    }

    public static void 记录(LocalPlayer p, 划动 stroke, 指向移动 sample, boolean start) {
        if (sample.角速度() == 0) return;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        var eye = p.getEyePosition(partial);
        var point = eye.add(Vec3.directionFromRotation(stroke.结束俯仰(),stroke.结束偏航()).scale(3));
        long now = Util.getMillis();
        if (start) {
            轨迹列表.clear();
            var first = eye.add(Vec3.directionFromRotation(stroke.起始俯仰(),stroke.起始偏航()).scale(3));
            轨迹列表.add(new 轨迹点(first,now,sample.角速度()));
        }
        if (!轨迹列表.isEmpty() && now - 轨迹列表.getFirst().时间 >= 寿命毫秒)
            轨迹列表.removeIf(node -> now - node.时间 >= 寿命毫秒);
        轨迹列表.add(new 轨迹点(point, now, sample.角速度()));
    }

    public static void 清除全部() { 轨迹列表.clear(); }

    public static void renderInWorld(RenderLevelStageEvent event) {
        if (轨迹列表.isEmpty()) return;
        long now = Util.getMillis();
        轨迹列表.removeIf(point -> now - point.时间 >= 寿命毫秒);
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

            float 透明度当前 = 当前.透明度(now);
            float 透明度下一 = 下一个.透明度(now);

            // 高速=亮白色，低速=淡蓝色
            float r当前 = 当前.速度 >= 高亮速度 ? 1.0f : 0.4f;
            float g当前 = 当前.速度 >= 高亮速度 ? 1.0f : 0.7f;
            float b当前 = 1.0f;

            float r下一 = 下一个.速度 >= 高亮速度 ? 1.0f : 0.4f;
            float g下一 = 下一个.速度 >= 高亮速度 ? 1.0f : 0.7f;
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

}
