package com.v2t.puellamagi.client.heartseed;

import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.foundation.client.render.牵引丝线;
import com.v2t.puellamagi.client.transformation.effect.牵引光丝;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Vector3f;
import static java.lang.Math.*;

/** 双手持物时，线头独立悬在惯用手一侧，丝线从亮点向外依次展开。 */
record 悬浮丝束(Vec3 原点, Vec3 右, Vec3 上, Vec3 前, double 时间, boolean 本人视角) {
    private static final int 分段 = 36;
    private double 飘幅() { return 本人视角 ? .255 : .54; }

    private Vec3 悬浮点(double t, double phase, double side, int strand) {
        double drift = 时间 * .052;
        double wave = t * PI * 1.82 - drift * 1.45;
        double spread = sin(t * PI * .86) * (.075 + .035 * cos(drift + t * PI));
        double y = .098 * sin(drift) + t * .49 + .18 * (sin(wave) - sin(-drift * 1.45))
                + spread * sin(phase + t * 5 - drift);
        double x = .064 * sin(drift * .79) + t * (1.04 - .07 * strand);
        double z = (本人视角 ? .32 : -1.18) * t + spread * cos(phase + t * 5 - drift);
        return 原点.add(右.scale(side * ((本人视角 ? .272 : .51) + 飘幅() * x)))
                .add(上.scale((本人视角 ? .018 : -.15) + 飘幅() * y))
                .add(前.scale((本人视角 ? .58 : .28) + 飘幅() * z));
    }

    Vec3 线头(int side) { return 悬浮点(0, 0, side, 0); }

    Vec3 绘制(PoseStack stack, MultiBufferSource buffers, Vec3 eye, double progress, int side, int color, float diameter) {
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
                    float gain = (float) 丝线过渡.帧.展开量(progress, t);
                    if (gain <= 0) break;
                    var point = 悬浮点(t, strand * PI, side, strand).subtract(tip).toVector3f();
                    var tangent = point.sub(previous, new Vector3f());
                    var normal = tangent.cross(eye.subtract(tip).toVector3f());
                    if (normal.lengthSquared() < 1e-10f) continue;
                    float width = diameter * 牵引丝线.宽度(strand, (float) 飘幅()) * (本人视角 ? .42f : 1) * (1 - t * .62f);
                    牵引丝线.线段(out, stack.last(), previous, point, normal.normalize(), width, t, time, color, gain * (1 - t*t));
                    previous = point;
                }
            }
            牵引光丝.contact(stack, buffers, new Vector3f(), time, (float) progress * (本人视角 ? .25f : .65f), color);
        } finally { stack.popPose(); }
        return tip;
    }
}
