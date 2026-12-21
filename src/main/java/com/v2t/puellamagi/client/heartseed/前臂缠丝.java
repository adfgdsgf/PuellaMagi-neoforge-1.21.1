package com.v2t.puellamagi.client.heartseed;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.foundation.client.render.牵引丝线;
import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static java.lang.Math.*;

/** 在手臂局部坐标中绕前臂画渐变光带，深度测试让袖子挡住背面的丝线。尺寸均为模型像素。 */
public final class 前臂缠丝 {
    private 前臂缠丝() {}

    public static void 原版(AbstractClientPlayer p, boolean left, ModelPart arm, PoseStack pose, MultiBufferSource buffers) {
        arm.visit(pose, (local, path, index, cube) -> {
            if (!path.isEmpty() || index != 0) return;
            var transform = new Matrix4f(local.pose()).scale(1f / 16).translate(
                    (cube.minX + cube.maxX) / 2, cube.maxY, (cube.minZ + cube.maxZ) / 2);
            var camera=Minecraft.getInstance().gameRenderer.getMainCamera();
            if(camera.getEntity()!=p || camera.isDetached()) {
                var 点=transform.transformPosition(new Vector3f(0,-1,0));
                手部挂点.记录手掌(p,left,new net.minecraft.world.phys.Vec3(点)
                        .add(camera.getPosition()).subtract(p.getPosition(camera.getPartialTickTime())));
            }
            绘制(p, left, buffers, transform, (cube.maxX - cube.minX) / 2, (cube.maxZ - cube.minZ) / 2);
        });
    }

    public static void 变身(AbstractClientPlayer p, boolean left, PoseStack pose, MultiBufferSource buffers) {
        // 对应角色骨架 bakeArm 归一化后的前臂轴。
        var transform = new Matrix4f(pose.last().pose()).scale(1f / 16).translate(left ? 6 : -6, 12, 0);
        绘制(p, left, buffers, transform, 1.85, 1.85);
    }

    public static void 骨架(AbstractClientPlayer p, boolean left, PoseStack pose, MultiBufferSource buffers,
                          Vector3f elbow, Vector3f palm) {
        if (!丝线光绘.可见(p)) return;
        var axis = elbow.sub(palm, new Vector3f());
        float length = axis.length();
        if (length < 1e-5f) return;
        var local = new Matrix4f(pose.last().pose()).translate(palm)
                .rotate(new Quaternionf().rotationTo(new Vector3f(0, -1, 0), axis.normalize()))
                .scale(length / 7.2f);
        绘制(p, left, buffers, local, 1.38, 1.38);
    }

    private static void 绘制(AbstractClientPlayer p, boolean left, MultiBufferSource buffers,
                           Matrix4f transform, double rx, double rz) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        double time = p.tickCount + camera.getPartialTickTime();
        int sign = left ? -1 : 1;
        boolean local = camera.getEntity() == p && !camera.isDetached();
        var wrist = new 掌部接触(rx, rz);
        double exit = local ? 手部挂点.记录前臂(p, left, transform, wrist) : Double.NaN;
        if (!丝线光绘.可见(p)) return;
        boolean held = Double.isFinite(exit);
        double progress = 丝线过渡.手臂显现(p, time, sign, local);
        if (progress <= 0) return;
        var stack = new PoseStack();
        stack.mulPose(transform);
        var out = buffers.getBuffer(牵引丝线.SILK);
        var normal = new Vector3f(0, 1, 0);
        int color = 丝线光绘.色彩(p);
        float diameter = p.getData(模组附件.丝线显现).当前().线径倍率();
        for (int strand = 0; strand < 2; strand++) {
            Vector3f prev = null;
            for (int i = 0; i <= 96; i++) {
                double t = i / 96.0;
                double power = 丝线过渡.帧.缠绕量(progress, t) * min(1, (held ? 1 - t : min(t, 1 - t)) * 10);
                double phase = time * .051 + strand * 2.0;
                // 受力时两股从同一接触点绕出，离开腕口后恢复各自的间距和波动。
                double spread = held ? min(1, t * 5) : 1;
                double a = (t * 2.35 * PI * 2 + (held ? strand * 2.0 * spread : phase)) * sign + (held ? exit : 0);
                double y = -1.05 - 6.1 * t + .34 * sin(t * 8 - phase) + strand * .46 * cos(t * 9);
                var next = wrist.截面(a, wrist.腕位() + (y - wrist.腕位()) * spread,
                        spread * .035 * sin(3 * a + time * .09)).toVector3f();
                if (prev != null && power > 0) {
                    float width = 牵引丝线.宽度(strand, 1) * diameter * (local ? 16 : 24);
                    牵引丝线.线段(out, stack.last(), prev, next, normal, width, (float) t, (float) time / 20, color, (float) power);
                }
                prev = next;
            }
        }
    }
}
