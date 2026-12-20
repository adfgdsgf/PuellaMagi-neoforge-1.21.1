package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 固定接触面和起点。终点只取决于当前射线，跨空隙不会换面，折返不累积走过的路径。 */
public record 定面延展(绘制平面 平面, Vec3 起点, double 半径, Vec3 初始向量) {
    public 定面延展(绘制平面 平面,Vec3 起点,double 半径) {
        this(平面,起点,半径,Vec3.ZERO);
    }

    public static 定面延展 起于(绘制平面 面,double 半径,碰撞场景 场景) {
        var 心=面.支点(半径);
        // 只为落点本身腾出半径，不让从眼睛到落点途中的窄缝把落点拉回。
        var 落点=new 球形摆放(场景).靠近(心,心,半径).orElse(心);
        return new 定面延展(面,落点,半径);
    }

    public Optional<Vec3> 末端(Vec3 眼,Vec3 方向,double 跨度,碰撞场景 场景) {
        return 末端(眼,方向,跨度,场景,Vec3.ZERO);
    }

    /** 屏幕位移和离面位移先合成一个世界目标，长度、扫掠和碰撞始终只求一次。 */
    public Optional<Vec3> 末端(Vec3 眼,Vec3 方向,double 跨度,碰撞场景 场景,Vec3 调整) {
        return 平面.指向(眼,方向).map(指向->{
            var 目标=起点.add(初始向量).add(指向.subtract(平面.原点())).add(调整);
            var 终点=滑移碰撞.限长(起点,目标,跨度);
            return 止于接触(起点,终点,场景);
        });
    }

    public Vec3 止于接触(Vec3 从,Vec3 到,碰撞场景 场景) {
        return 沿程扫掠.可达(场景,从,到,半径);
    }
}
