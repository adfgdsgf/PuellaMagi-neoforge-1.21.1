package com.v2t.puellamagi.client.heartseed;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.WeakHashMap;

/** 两侧前臂和悬浮线束各自展开或收回，不在左右两臂之间插值世界坐标。 */
final class 丝线过渡 {
    private static final double 展开刻数 = 8;
    private static final WeakHashMap<Player, 丝线过渡> 动画 = new WeakHashMap<>();

    record 帧(double 左, double 右, double 悬浮) {
        static final 帧 空 = new 帧(0, 0, 0);

        double 手臂(int side) { return side < 0 ? 左 : 右; }

        /** 局部进度为零时隐藏，前沿在各段经过时依次点亮。 */
        static double 展开量(double progress, double along) {
            double t = Math.clamp((progress * 1.24 - along) / .24, 0, 1);
            return t * t * (3 - 2 * t);
        }

        static double 缠绕量(double progress, double 距掌比例) {
            return 展开量(progress, 1 - 距掌比例);
        }
    }

    private double 收束时刻 = Double.NEGATIVE_INFINITY;

    /** 出线时收束，最后一根松开后恢复。中途再次出线从当前弯曲度继续。 */
    double 自由长度(double time, double cast) {
        if (cast > 0) 收束时刻 = Math.max(收束时刻,time - (1 - cast) * 展开刻数);
        return Math.clamp((time - 收束时刻) / 展开刻数,0,1);
    }

    // 只保留相对于角色的偏移，松线后转身不会把上一帧的世界坐标拖在身后。
    record 尾姿(Vec3 局部, double 受力) {}
    private 尾姿 尾部 = new 尾姿(Vec3.ZERO,0);

    static 尾姿 尾部(Player p) {
        return 动画.computeIfAbsent(p, ignored -> new 丝线过渡()).尾部;
    }

    static 尾姿 牵向(Player p, double time, Vec3 local, double cast) {
        var motion = 动画.computeIfAbsent(p, ignored -> new 丝线过渡());
        double free = motion.自由长度(time,cast);
        double force = 1 - free * free * (3 - 2 * free);
        motion.尾部 = new 尾姿(cast > 0 ? local : motion.尾部.局部,force);
        return motion.尾部;
    }

    private 帧 来源 = 帧.空;
    private 丝线手位 目标;
    private double 开始, 上次;
    private double 露出时刻 = Double.NaN;

    static 帧 读取(Player p, double time) {
        return 动画.computeIfAbsent(p, ignored -> new 丝线过渡()).更新(丝线手位.读取(p), time);
    }

    /** 原版换装时先降下旧物再画空手。等手臂模型真正出现才开始在新一侧卷线。 */
    static double 手臂显现(Player p, double time, int side, boolean local) {
        var frame = 读取(p, time);
        var motion = 动画.get(p);
        if (!local || motion.目标.悬浮() || motion.目标.方向() != side) return frame.手臂(side);
        if (Double.isNaN(motion.露出时刻)) motion.露出时刻 = time;
        return Math.min(frame.手臂(side), motion.来源.手臂(side) + (time - motion.露出时刻) / 展开刻数);
    }

    static void 清除(Player p) { 动画.remove(p); }

    帧 更新(丝线手位 pose, double time) {
        if (!pose.equals(目标) || time < 上次) 露出时刻 = Double.NaN;
        if (目标 == null || time < 上次 || time - 上次 > 展开刻数) {
            收束时刻 = Double.NEGATIVE_INFINITY;
            来源 = 帧.空;
            目标 = pose;
            开始 = time;
        } else if (!目标.equals(pose)) {
            来源 = 采样(time);
            目标 = pose;
            开始 = time;
        }
        上次 = time;
        return 采样(time);
    }

    private 帧 采样(double time) {
        double elapsed = (time - 开始) / 展开刻数;
        return new 帧(趋近(来源.左, !目标.悬浮() && 目标.方向() < 0, elapsed),
                趋近(来源.右, !目标.悬浮() && 目标.方向() > 0, elapsed),
                趋近(来源.悬浮, 目标.悬浮(), elapsed));
    }

    private static double 趋近(double value, boolean grow, double elapsed) {
        return grow ? Math.min(1, value + elapsed) : Math.max(0, value - elapsed);
    }
}
