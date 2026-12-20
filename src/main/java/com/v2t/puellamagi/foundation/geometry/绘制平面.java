package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 落笔时固定世界参照。相机移动时重投影，平行或倒向的射线没有落点。 */
public record 绘制平面(Vec3 原点,Vec3 法向,boolean 贴面) {
    public static 绘制平面 空中(Vec3 眼,Vec3 视线,double 深度) {
        return new 绘制平面(眼.add(视线.scale(深度)),视线.reverse(),false);
    }

    public Optional<Vec3> 投影(Vec3 眼,Vec3 方向,double 半径,double 射程) {
        return 交点(眼,方向,离面(半径),射程);
    }

    private double 离面(double 半径) {return 贴面 ? 半径+球形摆放.间隙 : 0;}

    public Vec3 支点(double 半径) {return 原点.add(法向.scale(离面(半径)));}

    /** 准星对着接触面，物体中心沿法向平移。斜视时仍然落在所指的方块上。 */
    public Optional<Vec3> 指向(Vec3 眼,Vec3 方向) {
        return 交点(眼,方向,0,Double.POSITIVE_INFINITY);
    }

    private Optional<Vec3> 交点(Vec3 眼,Vec3 方向,double 离面,double 射程) {
        double 正对=-方向.dot(法向);
        if(正对<=1e-6) return Optional.empty();
        double 距离=(眼.subtract(原点).dot(法向)-离面)/正对;
        return 距离>0 && 距离<=射程 ? Optional.of(眼.add(方向.scale(距离))) : Optional.empty();
    }
}
