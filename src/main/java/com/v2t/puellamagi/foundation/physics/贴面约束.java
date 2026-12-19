package com.v2t.puellamagi.foundation.physics;

import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.geometry.球组;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/** 同一切面上的材料共用支点法向。受压时保留贴合的一侧，厚度沿法向变化。 */
record 贴面约束(Vec3 切点,Vec3 法向,AABB 参照,double 容差) {
    static 贴面约束 取(AABB 参照,Vec3 支点,double 半径,double 容差) {
        var 外=球体扫掠.离盒向量(支点,参照);
        if(Math.abs(外.length()-半径)>容差) return null;
        return new 贴面约束(支点.subtract(外),外.normalize(),参照,容差);
    }

    球组.球 受夹(Vec3 自由点,double 原径,Vec3 实际,double 当前径,double 恢复径,List<AABB> 地形) {
        var 底=自由点.subtract(法向.scale(原径));
        if(Math.abs(底.subtract(切点).dot(法向))>容差) return null;
        var 差=实际.subtract(底);
        double 深=差.dot(法向);
        // 尚未抵达、已经滑离或碰到切面之前的障碍时，保留原本的运动接触。
        if(深 < -当前径-2*容差 || 深>原径+容差 ||
                差.subtract(法向.scale(深)).lengthSqr()>原径*原径) return null;
        double 径=恢复径;
        for(var 块:地形) {
            if(块.distanceToSqr(底.add(法向.scale(径)))>=径*径) continue;
            // 只有两侧边界相向时才存在夹持。单独擦过的边角仍由柔性滑动处理。
            if(!参照.expandTowards(法向.scale(2*原径)).intersects(块)) return null;
            if(块.contains(底.subtract(法向.scale(容差)))) return null;
            径=容纳半径(底,块,径);
        }
        if(径==原径 && 当前径==原径) return null;
        // 零净空保留一层接触精度内的截面，供下一步恢复。
        径=Math.max(容差*.5,径);
        return new 球组.球(底.add(法向.scale(径)),径);
    }

    /** 共用切点的球互相包含，在棱角处也能单调求解。 */
    private double 容纳半径(Vec3 底,AABB 块,double 上) {
        if(块.distanceToSqr(底)<=容差*容差) return 0;
        double 下=0;
        while(上-下>容差) {
            double 中=(上+下)*.5;
            if(块.distanceToSqr(底.add(法向.scale(中)))>=中*中) 下=中;
            else 上=中;
        }
        return 下;
    }
}
