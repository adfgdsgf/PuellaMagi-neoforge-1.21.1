package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 从观察点向期望位置摆放有体积的物体。沿接触面滑动，有限空间放不下时交给调用方处理。 */
public record 球形摆放(碰撞场景 场景) {
    private static final double 间隙=1e-4;

    /** 近似相切时消除摆放误差。远离表面和主动放进内部的落点不变。 */
    public static Vec3 对齐(Vec3 球心, double 半径, AABB 参照, double 容差) {
        var 径向=球体扫掠.离盒向量(球心,参照);
        double 距离=径向.length();
        if (距离==0 || Math.abs(距离-半径)>容差) return 球心;
        return 球心.add(径向.scale((半径-距离)/距离));
    }

    public Optional<Vec3> 靠近(Vec3 起点, Vec3 目标, double 半径) {
        if (!(半径>0 && Double.isFinite(半径))) throw new IllegalArgumentException("无效半径");
        var 当前=起点;
        // 观察点靠着墙或地面时，先给球心让出空间，避免一次零距离碰撞把它锁死。
        for (int i=0;i<6;i++) {
            var 碰=new 球体扫掠(当前,当前,半径).扫过(场景);
            if (!碰.命中()) break;
            var 法向=碰.外法向();
            if (法向.lengthSqr()<1e-12) return Optional.empty();
            当前=当前.add(法向.scale(碰.重叠深度()+间隙));
        }
        if (占用(当前,半径)) return Optional.empty();
        var 余=目标.subtract(当前);
        for (int i=0;i<3 && 余.lengthSqr()>间隙*间隙;i++) {
            var 碰=new 球体扫掠(当前,当前.add(余),半径).扫过(场景);
            if (!碰.命中()) return Optional.of(当前.add(余));
            var 法向=碰.外法向();
            当前=碰.位置().add(法向.scale(间隙));
            余=余.scale(1-碰.时刻());
            余=余.subtract(法向.scale(Math.min(0,余.dot(法向))));
        }
        return 占用(当前,半径)?Optional.empty():Optional.of(当前);
    }

    public boolean 占用(Vec3 位置,double 半径) {
        return new 球体扫掠(位置,位置,半径).扫过(场景).命中();
    }
}
