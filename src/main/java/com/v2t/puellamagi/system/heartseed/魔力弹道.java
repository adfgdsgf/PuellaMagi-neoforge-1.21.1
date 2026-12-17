package com.v2t.puellamagi.system.heartseed;

import net.minecraft.world.phys.Vec3;

/** 发射时快照。碰撞与连续动画使用同一条以游戏刻为单位的弹道。 */
public record 魔力弹道(Vec3 起点, Vec3 方向, double 射程, double 弹速, int 档位, boolean 左手) {
    public static final int 凝聚时间 = 2;

    public double 大小() { return Math.sqrt(档位); }
    public double 半径() { return .097 * 大小(); }

    public double 距离(double age) {
        return Math.clamp((age - 凝聚时间) * 弹速, 0, 射程);
    }

    public Vec3 位置(double distance) {
        return 起点.add(方向.scale(distance));
    }

    public double 寿命() { return 凝聚时间 + 射程 / 弹速; }
}
