package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 固定接触面和起点。终点只取决于当前射线，跨空隙不会换面，折返不累积走过的路径。 */
public record 定面延展(绘制平面 平面, Vec3 起点, double 半径) {
    public static 定面延展 起于(绘制平面 面,double 半径,碰撞场景 场景) {
        var 心=面.支点(半径);
        // 只为落点本身腾出半径，不让从眼睛到落点途中的窄缝把落点拉回。
        var 落点=new 球形摆放(场景).靠近(心,心,半径).orElse(心);
        return new 定面延展(面,落点,半径);
    }

    public Optional<Vec3> 末端(Vec3 眼,Vec3 方向,double 跨度,碰撞场景 场景) {
        return 平面.指向(眼,方向).map(指向->{
            var 目标=起点.add(指向.subtract(平面.原点()));
            var 终点=滑移碰撞.限长(起点,目标,跨度);
            var 路=new 球体扫掠(起点,终点,半径);
            var 碰=路.扫过(场景);
            if(!碰.命中()) return 终点;
            // 沿原方向停在第一处接触之前，避免浮点误差把相切判成穿入。
            double 长=起点.distanceTo(终点);
            return 长==0 ? 起点 : 路.球心(Math.max(0,碰.时刻()-球形摆放.间隙/长));
        });
    }
}
