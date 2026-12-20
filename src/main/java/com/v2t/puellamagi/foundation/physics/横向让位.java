package com.v2t.puellamagi.foundation.physics;

import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** 一个材料样本的横向净空。压缩比例决定可摊开的面积，地形和受力偏心决定让位方向。 */
record 横向让位(Vec3 原点,double 原径,Vec3 偏向,List<AABB> 障碍) {
    record 截面(Vec3 中心,double 半宽) {}

    static 横向让位 测量(碰撞场景 场景,Vec3 点,double 径,double 最薄,Vec3 偏向) {
        double 最宽=径*Math.sqrt(径/最薄);
        var 范围=new AABB(点,点).inflate(2*最宽-径,径,2*最宽-径);
        if(!场景.可查询(范围)) return new 横向让位(点,径,Vec3.ZERO,List.of(范围));
        var 地形=new ArrayList<AABB>();
        场景.收集(范围,盒->{
            if(盒.maxY>范围.minY && 盒.minY<范围.maxY) 地形.add(盒);
        });
        return new 横向让位(点,径,偏向,地形);
    }

    截面 求(double 竖径) {
        var 点=原点.subtract(0,原径-竖径,0);
        if(竖径>=原径) return new 截面(点,原径);
        double 宽=原径*Math.sqrt(原径/竖径);
        double 可移=(宽-原径)*.5;
        var 让=偏向.scale(可移);
        for(var 盒:障碍) {
            var 外=球体扫掠.离盒向量(点,盒).multiply(1,0,1);
            double 距=外.length();
            if(距<=0 || 距>=宽+可移) continue;
            var 法=外.scale(1/距);
            // 复用绳索的切向滑移。受阻一侧保持贴面，把还能让出的宽度给另一侧。
            double 退=Math.min(可移,Math.max(0,(宽-距)*.5));
            让=滑移碰撞.沿面分量(让.subtract(法.scale(退)),法).add(法.scale(退));
        }
        if(让.lengthSqr()>可移*可移) 让=让.normalize().scale(可移);
        var 目标=点.add(让);
        for(var 盒:障碍)
            宽=Math.min(宽,Math.sqrt(球体扫掠.离盒向量(目标,盒).horizontalDistanceSqr()));
        // 侧上方棱角可能落在外接盒内。原球所在的空间一定可用。
        if(宽<原径) return new 截面(点,原径);
        return new 截面(目标,宽);
    }
}
