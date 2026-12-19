package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 每步以剩余距离计算还能刹停的速度。改变驱动目标不会清空原速度。 */
public record 位置追随(double 惯性,double 每刻冲量,double 巡航速度) {
    public 位置追随 {
        if(!(惯性>0 && 每刻冲量>=0 && 巡航速度>=0 && Double.isFinite(惯性+每刻冲量+巡航速度)))
            throw new IllegalArgumentException("运动参数无效");
    }

    /** 以可用加速度跨过一个特征长度所需的时间作为回正时间尺度。分步积分时保留相同比例的余差。 */
    public double 复位比例(double 尺度,double 时长) {
        if(尺度<=0 || 时长<=0) return 0;
        double 频率=Math.min(巡航速度/尺度,Math.sqrt(每刻冲量/(惯性*尺度)));
        return -Math.expm1(-频率*时长);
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

    public record 通过结果(Vec3 速度,boolean 完成) {}

    /** 以目标为通过点。达到巡航速度或本步将越过目标所在截面时停止施力，不减速折返。 */
    public 通过结果 穿过(Vec3 位置,Vec3 原速,Vec3 目标) {
        var 差=目标.subtract(位置);
        var 方向=差.normalize();
        if(每刻冲量==0 || 巡航速度==0 || 方向.lengthSqr()==0) return new 通过结果(原速,true);
        var 调整=速度修正.顺势(原速,方向.scale(巡航速度));
        var 新速=调整.施力(惯性,每刻冲量);
        return new 通过结果(新速,新速.equals(调整.目标()) || 新速.dot(差)>=差.lengthSqr());
    }
}
