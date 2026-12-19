package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.flow.星光;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.v2t.puellamagi.client.heartseed.魔力弹特效.光弹;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import com.v2t.puellamagi.system.heartseed.魔力弹道;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import static java.lang.Math.*;

/** 光弹与强化共用一次提交。预乘色允许蓝色外壳遮住亮天空，柔光在暗背景上叠亮。 */
public final class 魔力光绘 {
    private static final double 拖尾时长 = 1.3;
    private final BufferBuilder mesh;
    private final Matrix4f matrix;
    private final Vec3 eye, right, up;
    public static final int 银白 = 0xebfaff, 冰蓝 = 0x58dfff, 湛蓝 = 0x225fff, 紫 = 0x957bff;

    private 魔力光绘(RenderLevelStageEvent event) {
        var camera = event.getCamera();
        eye = camera.getPosition();
        right = new Vec3(camera.getLeftVector()).scale(-1);
        up = new Vec3(camera.getUpVector());
        matrix = event.getPoseStack().last().pose();
        mesh = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
    }

    public static void 绘制(RenderLevelStageEvent event) {
        var world = Minecraft.getInstance().level;
        if (world == null) return;
        魔力光绘 draw = null;
        if (感应微光.可见(world.getGameTime())) {
            draw = new 魔力光绘(event);
            感应微光.绘制(draw, draw.eye, world.getGameTime() + event.getCamera().getPartialTickTime());
        }
        for (var player : world.players()) {
            var 星 = player.getExistingData(模组附件.魔力显现).orElse(null);
            if (星 != null) {
                if (draw == null) draw = new 魔力光绘(event);
                draw.绘制星光(星, world.getGameTime() - 星.时刻() + event.getCamera().getPartialTickTime());
            }
            int level = 强化流光.可见强度(player, event);
            if (level == 0) continue;
            if (draw == null) draw = new 魔力光绘(event);
            强化流光.绘制(draw, player, level, event.getCamera().getPartialTickTime());
        }
        for (var bolt : 魔力弹特效.当前光弹()) {
            double age = world.getGameTime() - bolt.开始 + event.getCamera().getPartialTickTime();
            if (age < 0 || age >= bolt.结束 + 魔力弹特效.散逸时间) continue;
            Vec3 center = bolt.位置(age);
            var bounds = new AABB(center, bolt.位置(age - 拖尾时长)).inflate(2 * bolt.截面.尺度());
            if (!event.getFrustum().isVisible(bounds)) continue;
            if (draw == null) draw = new 魔力光绘(event);
            draw.绘制弹体(bolt, center, age);
        }
        if (draw == null) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        try {
            即时网格.绘制(draw.mesh);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private void 绘制星光(星光 星, double 经过) {
        Vec3 中 = 星.插值(经过);
        if (中.distanceToSqr(eye) < .01) return;
        double 相位 = (星.时刻() % 1200 + 经过) * PI / 20;
        if (经过 < 2) 尖芒(中, 星.前(), .05, .7 * min(1, 2 - 经过), 冰蓝);
        星芒(中, .052 + .006 * sin(相位), .92);
        for (int i = 0; i < 3; i++) {
            double 角 = 相位 + i * TAU / 3;
            var 侧 = 中.add(right.scale(星光.结构.截面().半径() * cos(角))).add(up.scale(星光.结构.截面().半径() * sin(角)));
            晕(侧, .03, .85, 紫, .45, 10);
            闪光(侧, .029, .92);
        }
    }

    private void 绘制弹体(光弹 b, Vec3 center, double age) {
        double size = b.截面.尺度(), power = b.强度(age);
        if (age >= b.结束) {
            散逸(b, center, (age - b.结束) / 魔力弹特效.散逸时间, power);
            return;
        }
        double flight = age - 魔力弹道.凝聚时间;
        double radius = b.截面.半径() * (.35 + .65 * power);
        if (flight < 0) {
            // 三股魔力在施放点盘旋收拢，末端比起端更亮。
            for (int i = 0; i < 3; i++) {
                double phase = i * 2 * PI / 3 + age * 2.5;
                Vec3 prev = center, prevSide = Vec3.ZERO;
                for (int k = 0; k <= 32; k++) {
                    double t = k / 32.0;
                    var side = 径向(b, phase + 3.7 * t);
                    Vec3 p = center.add(side.scale((.18 - .10 * power + .105 * t) * size))
                            .add(b.轨迹.方向().scale(-.08 * t));
                    if (k > 0) {
                        double fade = sqrt(1-t) * min(1, t*12);
                        带(prev, p, prevSide, side, .022 * size * fade, .33 * fade, 湛蓝);
                        带(prev, p, prevSide, side, .005 * size * fade, .96 * fade, i == 1 ? 紫 : 冰蓝);
                    }
                    if (k % 9 == 4) 晕(p, .012*size*(1-t), 1-t, 银白, .4, 8);
                    prevSide = side;
                    prev = p;
                }
            }
        } else {
            double span = min(flight, 拖尾时长);
            Vec3 tail = b.位置(age - span);
            尖芒(center, tail, radius * 1.05, .85, 湛蓝);
            尖芒(center, tail, radius * .34, 1, 冰蓝);
            尖芒(center, tail, radius * .105, 1, 银白);
            for (int i = 0; i < 2; i++) {
                Vec3 prev = center;
                for (int k = 1; k <= 24; k++) {
                    double t = k / 24.0;
                    var p = b.位置(age - t * span).add(径向(b, PI * i + age * .7 - 6*t)
                            .scale(radius * (1.15 + .5*t) * sin(t * PI)));
                    var side = 带法线(prev, p.subtract(prev));
                    带(prev, p, side, side, radius * .088 * (1-t), .94 * (1-t), i == 0 ? 冰蓝 : 紫);
                    prev = p;
                }
            }
        }
        星芒(center, radius, power);
    }

    private static Vec3 径向(光弹 b, double angle) {
        return b.横.scale(cos(angle)).add(b.纵.scale(sin(angle)));
    }

    private void 散逸(光弹 b, Vec3 at, double t, double power) {
        double r = b.截面.尺度() * (b.命中 ? .87 : .52) * (1 - pow(1-t, 3));
        var center = at.subtract(b.轨迹.方向().scale(.035));
        星芒(center, .16 * b.截面.尺度() * (1-t), min(1, power));
        // 接触面上的断续弧光与向来路飞溅的菱形碎光。
        if (b.命中) {
            Vec3 prevSide = b.横, prev = center.add(prevSide.scale(r));
            for (int i = 1; i <= 56; i++) {
                double a = i * PI / 28;
                var side = 径向(b, a);
                var next = center.add(side.scale(r));
                double glow = power * pow(.55 + .45 * cos(3*a+2*t), 2);
                带(prev, next, prevSide, side, .13 * (1-t), .45 * glow, 湛蓝);
                带(prev, next, prevSide, side, .023 * (1-t), glow, 冰蓝);
                prevSide = side;
                prev = next;
            }
        }
        int count = eye.distanceToSqr(center) < 24 * 24 ? 28 : 12;
        for (int i = 0; i < count; i++) {
            double phase = i * 2.39996 + .17 * sin(i*17);
            double weight = .6 + .4 * cos(i * 5.4);
            Vec3 ray = 径向(b, phase).add(b.轨迹.方向().scale(-.55 + .48 * sin(phase * 4)));
            var p = center.add(ray.scale(r * (1 + .55 * cos(i * 7.3))));
            var tail = p.subtract(ray.scale(r * (1-t) * weight));
            double width = .045 * b.截面.尺度() * (1-t) * weight;
            int color = i % 3 == 0 ? 紫 : 冰蓝;
            尖芒(p, tail, width * 2.6, .52 * power, 湛蓝);
            尖芒(p, tail, width * .65, power, color);
            晕(p, .075 * weight * b.截面.尺度(), .68*power, color, .28, 8);
            晕(p, .029 * weight * b.截面.尺度(), power, 银白, .38, 6);
            if (weight > .88) 闪光(p, .077 * b.截面.尺度() * (1-t), power);
        }
    }

    void 闪光(Vec3 p, double r, double light) {
        for (int sign = -1; sign <= 1; sign += 2) {
            尖芒(p, p.add(right.scale(sign*r)), r * .067, light, 冰蓝);
            尖芒(p, p.add(up.scale(sign*r*.72)), r * .052, light, 银白);
        }
    }

    private void 星芒(Vec3 p, double r, double brightness) {
        晕(p, 4*r, .29*brightness, 湛蓝, .10, 20);
        晕(p, 1.6*r, brightness, 湛蓝, .96, 20);
        晕(p, r, brightness, 冰蓝, .82, 20);
        晕(p, .67*r, brightness, 银白, .32, 16);
        闪光(p, r * 2.6, brightness);
    }

    Vec3 带法线(Vec3 pos, Vec3 tangent) {
        return tangent.cross(eye.subtract(pos)).normalize();
    }

    private void 尖芒(Vec3 root, Vec3 tip, double width, double light, int color) {
        var normal = 带法线(root, tip.subtract(root)).scale(width);
        for (int sign = -1; sign <= 1; sign += 2) {
            点(root, color, light, .65 * light);
            点(root.add(normal.scale(sign)), color, 0, 0);
            点(tip, color, 0, 0);
        }
    }

    void 晕(Vec3 center, double r, double light, int rgb, double opacity, int steps) {
        var prev = center.add(right.scale(r));
        for (int i = 1; i <= steps; i++) {
            double theta = 2 * PI * i / steps;
            var next = center.add(right.scale(r*cos(theta))).add(up.scale(r*sin(theta)));
            点(center, rgb, light, light * opacity);
            点(prev, rgb, 0, 0);
            点(next, rgb, 0, 0);
            prev = next;
        }
    }

    // 相邻弧段共用端点法线，外缘无楔形缺口。
    void 带(Vec3 a, Vec3 b, Vec3 startNormal, Vec3 endNormal, double width, double light, int rgb) {
        for (int sign = -1; sign <= 1; sign += 2) {
            var outerA = a.add(startNormal.scale(sign * width));
            var outerB = b.add(endNormal.scale(sign * width));
            点(a, rgb, light, light*.65);
            点(b, rgb, light, light*.65);
            点(outerA, rgb, 0, 0);
            点(b, rgb, light, light*.65);
            点(outerA, rgb, 0, 0);
            点(outerB, rgb, 0, 0);
        }
    }

    private void 点(Vec3 p, int rgb, double light, double alpha) {
        float gain = (float) min(1, light) / 255f;
        mesh.addVertex(matrix, (float)(p.x-eye.x), (float)(p.y-eye.y), (float)(p.z-eye.z))
                .setColor((rgb >> 16) * gain, (rgb >> 8 & 255) * gain, (rgb & 255) * gain, (float) min(1,alpha));
    }
}
