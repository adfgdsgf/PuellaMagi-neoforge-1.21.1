package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 每步可用冲量有限。先对抗重力，剩下的分别用于沿意图推进、消除偏离意图的速度。 */
public record 有限推力(double 冲量, double 推进比例, double 阻力, double 起步借用, double 变向比例, double 制动比例) {
    public 有限推力(double 冲量, double 推进比例, double 阻力) {
        this(冲量, 推进比例, 阻力, 1, 1 - 推进比例, 1 - 推进比例);
    }

    private static boolean 比例(double 值) { return 值 >= 0 && 值 <= 1; }

    public 有限推力 {
        if (!(冲量 >= 0 && Double.isFinite(冲量) && 比例(推进比例) && 比例(阻力)
                && 比例(起步借用) && 比例(变向比例) && 比例(制动比例)))
            throw new IllegalArgumentException("无效的推力分配");
    }

    /** 维持定速需要的推力由阻力决定。未用于消除侧滑的份额可以帮助起步。 */
    public Vec3 推进(Vec3 原速, Vec3 输入, double 质量, double 重力) {
        if (!(质量 > 0 && Double.isFinite(质量) && Double.isFinite(重力))) throw new IllegalArgumentException("无效的受力参数");
        double 托举 = Math.min(Math.abs(重力) * 质量, 冲量);
        double 可用 = 冲量 - 托举;
        var 惯性 = 原速.scale(1 - 阻力);
        var 方向 = 输入.normalize();
        double 维持 = 可用 * 推进比例 * Math.min(1, 输入.length());
        double 前速 = 惯性.dot(方向);
        var 顺向 = 方向.scale(Math.max(0, 前速));
        var 对齐 = new 速度修正(惯性, 顺向);
        double 需求 = 对齐.所需冲量(质量);
        double 已用 = Math.min(可用 * (维持 > 0 ? 变向比例 : 制动比例), 需求);
        var 速度 = 对齐.施力(质量, 已用);
        if (维持 > 0 && (前速 >= 0 || 已用 >= 需求)) {
            double 巡航 = 阻力 > 0 ? 维持 / (质量 * 阻力) : 顺向.length() + 维持 / 质量;
            var 推进 = 速度修正.顺势(顺向, 方向.scale(巡航));
            double 余量 = 可用 - 已用;
            double 起步 = Math.min(余量, 维持) + Math.max(0, 余量 - 维持) * 起步借用;
            速度 = 速度.add(推进.施力(质量, 起步).subtract(顺向));
        }
        double 余重 = Math.max(0, Math.abs(重力) - 托举 / 质量);
        return 速度.add(0, -Math.copySign(余重, 重力), 0);
    }
}
