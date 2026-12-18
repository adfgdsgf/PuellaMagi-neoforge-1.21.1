package com.v2t.puellamagi.client.heartseed;

import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.foundation.client.render.牵引丝线;
import com.v2t.puellamagi.client.transformation.effect.辉光;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Vector3f;
import java.util.Optional;
import static java.lang.Math.*;

/** 双手持物时，线头独立悬在惯用手一侧，丝线从亮点向外依次展开。 */
record 悬浮丝束(Vec3 原点, Vec3 右, Vec3 上, Vec3 前, double 时间, boolean 本人视角, Optional<Vec3> 托物点) {
    private static final int 分段 = 36;
    private double 飘幅() { return 本人视角 ? .255 : .54; }

    private Vec3 悬浮点(double t, double phase, int side, int strand) {
        double drift = 时间 * .052;
        double wave = t * PI * 1.82 - drift * 1.45;
        double spread = sin(t * PI * .86) * (.075 + .035 * cos(drift + t * PI));
        double y = t * .49 + .18 * (sin(wave) - sin(-drift * 1.45))
                + spread * sin(phase + t * 5 - drift);
        double x = t * (1.04 - .07 * strand);
        double z = (本人视角 ? .32 : -1.18) * t + spread * cos(phase + t * 5 - drift);
        return 线头(side).add(右.scale(side * 飘幅() * x)).add(上.scale(飘幅() * y)).add(前.scale(飘幅() * z));
    }

    private Vec3 线头(int side) {
        if (托物点.isPresent()) return 托物点.get();
        double drift = 时间 * .052;
        return 原点.add(右.scale(side * ((本人视角 ? .272 : .51) + 飘幅() * .064 * sin(drift * .79))))
                .add(上.scale((本人视角 ? .018 : -.15) + 飘幅() * .098 * sin(drift)))
                .add(前.scale(本人视角 ? .58 : .28));
    }

    Vec3 引向(int side, Vec3 first) {
        var delta = first.subtract(线头(side));
        var unit = delta.scale(1 / Math.max(飘幅()*2,delta.length()));
        return new Vec3(unit.dot(右),unit.dot(上),unit.dot(前));
    }

    // 两股保留本来的波动，受力后尾端逐渐并到主线上。拾取和出线共用这个末端。
    Vec3 取点(double t, int side, int strand, 丝线过渡.尾姿 pose) {
        var point = 悬浮点(t,strand*PI,side,strand);
        if (pose.受力() == 0) return point;
        var root = 线头(side);
        var axis = pose.局部();
        var delta = 右.scale(axis.x).add(上.scale(axis.y)).add(前.scale(axis.z)).scale(飘幅());
        var wave = point.subtract(root.lerp(悬浮点(1,strand*PI,side,strand),t));
        var taut = root.add(delta.scale(t)).add(wave.scale(.32 * (1-t)));
        return point.lerp(taut,pose.受力());
    }

    Vec3 出口(int side, 丝线过渡.尾姿 pose) { return 取点(1,side,0,pose); }

    Vec3 绘制(PoseStack stack, MultiBufferSource buffers, Vec3 eye, double progress, 丝线过渡.尾姿 pose, int side, int color, float diameter) {
        var tip = 线头(side);
        var pos = tip.subtract(eye);
        float time = (float) 时间 / 20;
        stack.pushPose();
        try {
            stack.translate(pos.x, pos.y, pos.z);
            var out = buffers.getBuffer(牵引丝线.SILK);
            for (int strand = 0; strand < 2; strand++) {
                var previous = new Vector3f();
                for (int i = 1; i <= 分段; i++) {
                    float t = (float) i / 分段;
                    // 已牵住的主线从末端引出，切换持物时整条过渡，不能把中间一截裁掉。
                    float gain = (float)(pose.受力() > 0 ? progress : 丝线过渡.帧.展开量(progress,t));
                    if (gain <= 0) break;
                    var point = 取点(t,side,strand,pose).subtract(tip).toVector3f();
                    var tangent = point.sub(previous, new Vector3f());
                    var normal = tangent.cross(eye.subtract(tip).toVector3f());
                    if (normal.lengthSquared() < 1e-10f) continue;
                    float fade = (float)(t * (1 - pose.受力()));
                    float width = diameter * 牵引丝线.宽度(strand, (float) 飘幅()) * (本人视角 ? .42f : 1) * (1 - fade * .62f);
                    牵引丝线.线段(out, stack.last(), previous, point, normal.normalize(), width, t, time, color, gain * (1 - fade*fade));
                    previous = point;
                }
            }
            if (托物点.isEmpty()) {
                var glow = new 辉光(stack,buffers.getBuffer(RenderType.lightning()),time,color);
                float radius = 本人视角 ? .006f : .021f;
                glow.diamond(0,0,0,radius*2,(float)progress*.22f);
                glow.diamond(0,0,0,radius,(float)progress);
            }
        } finally { stack.popPose(); }
        return 出口(side,pose);
    }
}
