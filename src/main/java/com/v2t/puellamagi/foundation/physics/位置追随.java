package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 每步以剩余距离计算还能刹停的速度。改变驱动目标不会清空原速度。 */
public record 位置追随(double 惯性,double 每刻冲量,double 巡航速度) {
    public 位置追随 {
        if(!(惯性>0 && 每刻冲量>=0 && 巡航速度>=0 && Double.isFinite(惯性+每刻冲量+巡航速度)))
            throw new IllegalArgumentException("运动参数无效");
    }

    public Vec3 驱动(Vec3 位置,Vec3 原速,Vec3 目标) {
        if(目标==null || 每刻冲量==0) return 原速;
        var 差=目标.subtract(位置);
        double 距离=差.length(),加速=每刻冲量/惯性;
        // 当前步先移动，之后逐步减速。最后一步允许恰好抵达。
        double 可停=Math.sqrt(2*加速*距离+加速*加速/4)-加速/2;
        double 速度=Math.min(巡航速度,Math.min(距离,可停));
        var 期望=距离<=加速 && 距离<=巡航速度?差:差.normalize().scale(速度);
        return new 速度修正(原速,期望).施力(惯性,每刻冲量);
    }
}
