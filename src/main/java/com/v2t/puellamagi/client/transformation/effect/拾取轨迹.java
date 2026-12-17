package com.v2t.puellamagi.client.transformation.effect;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 仅由拾取通知中的起点和实时收取位置决定，不参与范围、权限或物品归属判定。 */
record 拾取轨迹(Vec3 start, int ticks) {
    static 拾取轨迹 from(Vec3 start, Vec3 receiver) {
        // 近处看得清绕线，远处增加飞行时间，避免以固定速度横穿长距离。
        double distance = start.distanceTo(receiver);
        return new 拾取轨迹(start, 10 + (int) Math.ceil(6 * Math.log1p(distance)));
    }

    record 帧(Vec3 item, Vec3 tip, float wound, float tension, float scale) {}

    /** 已由技能缠好的物品直接进入回拉阶段，避免再出一次线。 */
    帧 收尾(float time, Vec3 receiver) {
        var frame = sample(Math.min(ticks, time + ticks * 起拉时刻), receiver);
        return new 帧(frame.item, frame.item, 1, 1, frame.scale);
    }

    private static final float 起拉时刻 = .37f;
    int 收尾刻数() { return (int) Math.ceil(ticks * (1 - 起拉时刻)); }

    帧 sample(float time, Vec3 receiver) {
        float t = Math.clamp(time / ticks, 0f, 1f);
        float cast = ease(t / .18f);
        float wound = ease((t - .18f) / .19f);
        float phase = ease((t - 起拉时刻) / (1 - 起拉时刻));
        float scale = 1 - ease((t - .83f) / .17f);
        double distance = start.distanceTo(receiver);
        // 在对数距离上匀滑收线。远物先快后慢，最后几格仍能看清入手过程。
        double pull = phase;
        if (distance > 0 && phase > 0 && phase < 1)
            pull = 1 - Math.expm1((1 - (double)phase) * Math.log1p(distance)) / distance;
        double arc = Math.min(.55, distance * .26);
        Vec3 item = start.lerp(receiver, pull).add(0, arc * 4 * pull * (1 - pull), 0);
        return new 帧(item, receiver.lerp(item, cast), wound, (float)pull, scale);
    }

    private static float ease(float value) {
        float t = Math.clamp(value, 0f, 1f);
        return t*t*(3-2*t);
    }
}
