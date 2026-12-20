package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 作用范围由调用方的扫掠决定。路径只约束法向自由度，轴向可以自然滑出。两端重合时约束到点。 */
public record 路径约束(Vec3 起点,Vec3 终点,Vec3 面法向) {
    public 路径约束(Vec3 起点,Vec3 终点) {this(起点,终点,Vec3.ZERO);}

    public static 路径约束 贴面(Vec3 支点,Vec3 法向) {
        return new 路径约束(支点,支点,法向.normalize());
    }

    private Vec3 法向分量(Vec3 值,Vec3 轴) {
        return 面法向.lengthSqr()>0 ? 面法向.scale(值.dot(面法向)) : 值.subtract(轴.scale(值.dot(轴)));
    }

    public double 位置比例(Vec3 点) {
        var 跨=终点.subtract(起点);
        return 跨.lengthSqr()==0?0:Math.clamp(点.subtract(起点).dot(跨)/跨.lengthSqr(),0,1);
    }

    public Vec3 修正(Vec3 位置,Vec3 速度,位置追随 驱动) {
        return 修正(位置,速度,驱动,0);
    }

    /** 扩展影响区内按场的尺度逐步回正，轻物不会在一刻内跨完整个场。 */
    public Vec3 修正(Vec3 位置,Vec3 速度,位置追随 驱动,double 尺度) {
        return 修正(位置,速度,驱动,尺度,Vec3.ZERO);
    }

    /** 行走只释放主动横穿的水平方向。先剔除该方向的偏差和惯性，再分配有限的回正冲量。 */
    public Vec3 修正(Vec3 位置,Vec3 速度,位置追随 驱动,double 尺度,Vec3 行走) {
        var 轴=终点.subtract(起点).normalize();
        var 偏移=位置.subtract(起点);
        var 横偏=法向分量(偏移,轴);
        var 横速=法向分量(速度,轴);
        if(行走.horizontalDistanceSqr()>0) {
            var 水平轴=(面法向.lengthSqr()>0 ? new Vec3(-面法向.z,0,面法向.x) : 轴.multiply(1,0,1)).normalize();
            var 横穿=行走.multiply(1,0,1).subtract(水平轴.scale(行走.dot(水平轴))).normalize();
            横偏=横偏.subtract(横穿.scale(横偏.dot(横穿)));
            横速=横速.subtract(横穿.scale(横速.dot(横穿)));
        }
        double 比例=尺度>0?驱动.复位比例(尺度,1):1;
        return 驱动.驱动(横偏.scale(比例),横速,Vec3.ZERO).subtract(横速);
    }
}
