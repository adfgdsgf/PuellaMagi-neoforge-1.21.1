package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;

/** 用一次旋转把视口的横纵基底放平到目标面。角位移按同一长度换算，避免远处的透视放大。 */
public record 平面运笔(Vec3 起点,Vec3 横,Vec3 纵,double 尺度,Vec3 变径方向) {
    public static 平面运笔 取(绘制平面 面,Vec3 眼,Vec3 视线,Vec3 屏右,double 笔宽,double 最小尺度) {
        var 法=面.法向();
        var 向眼=视线.reverse();
        var 和=法.add(向眼);
        // 将视点法向旋至绘制面法向的最短旋转，在屏幕切平面上等价于一次反射。
        var 右=屏右.subtract(和.scale(屏右.dot(法)/Math.max(1e-8,1+向眼.dot(法)))).normalize();
        var 点=面.投影(眼,视线,笔宽,Double.MAX_VALUE).orElse(面.原点().add(法.scale(笔宽)));
        return new 平面运笔(点,右,法.cross(右),Math.max(最小尺度,眼.distanceTo(点)),面.贴面()?法:Vec3.ZERO);
    }

    public Vec3 落点(double 横角,double 纵角,double 径差) {
        return 起点.add(横.scale(Math.toRadians(横角)*尺度))
                .subtract(纵.scale(Math.toRadians(纵角)*尺度)).add(变径方向.scale(径差));
    }
}
