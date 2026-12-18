package com.v2t.puellamagi.foundation.input;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 一次划动保留起止视角。幅度、平面方向和中心射线均由同一条轨迹推导。 */
public record 划动(float 起始偏航, float 起始俯仰, float 结束偏航, float 结束俯仰) {
    public float 横移() { return Mth.wrapDegrees(结束偏航 - 起始偏航); }
    public float 纵移() { return 结束俯仰 - 起始俯仰; }
    public float 幅度() { return (float) Math.hypot(横移(), 纵移()); }
    public float 倾角() { return (float) Math.atan2(-纵移(), 横移()); }
    public Vec3 起点方向() { return Vec3.directionFromRotation(起始俯仰,起始偏航); }
    public Vec3 终点方向() { return Vec3.directionFromRotation(结束俯仰,结束偏航); }
    public Vec3 中心方向() {
        return Vec3.directionFromRotation(起始俯仰 + 纵移() / 2, 起始偏航 + 横移() / 2);
    }

    public boolean 有效() {
        return Math.abs(起始俯仰) <= 90 && Math.abs(结束俯仰) <= 90
                && Math.abs(起始偏航) <= 180 && Math.abs(结束偏航) <= 180 && 幅度() > 0;
    }
}
