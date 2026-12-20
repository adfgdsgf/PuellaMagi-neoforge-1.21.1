package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;

/** 沿路径逐段查询。斜向长段不扫描整片外接方体，未加载区域不会被当作空气。 */
public final class 沿程扫掠 {
    private 沿程扫掠() {}

    public static Vec3 可达(碰撞场景 场景,Vec3 起点,Vec3 终点,double 径) {
        double 长=起点.distanceTo(终点);
        if(!Double.isFinite(长) || 长==0) return 起点;
        var 从=起点;
        for(double 已走=0;已走<长;已走+=SectionPos.SECTION_SIZE) {
            double 里程=已走+SectionPos.SECTION_SIZE;
            var 到=里程>=长 ? 终点 : 起点.lerp(终点,里程/长);
            var 路=new 球体扫掠(从,到,径);
            boolean 可查=场景.可查询(路.范围());
            if(!可查) {
                double 左=0,右=1;
                while((右-左)*从.distanceTo(到)>球形摆放.间隙) {
                    double 中=(左+右)*.5;
                    if(场景.可查询(new 球体扫掠(从,路.球心(中),径).范围())) 左=中;
                    else 右=中;
                }
                if(左==0) return 从;
                到=路.球心(左);
                路=new 球体扫掠(从,到,径);
            }
            var 碰=路.扫过(场景);
            if(碰.命中()) return 路.球心(Math.max(0,碰.时刻()-球形摆放.间隙/从.distanceTo(到)));
            if(!可查) return 到;
            从=到;
        }
        return 终点;
    }
}
