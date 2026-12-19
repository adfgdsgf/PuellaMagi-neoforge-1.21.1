package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** 沿笔迹按弧长撒点。平面笔留在画面内，空间笔的截面始终垂直于局部走向。 */
public enum 笔形 {
    圆面, 随行截面;

    private static final double 黄金角=PI*(3-sqrt(5));
    public static final 截面 初始=new 截面(new Vec3(1,0,0),new Vec3(0,1,0));

    public record 截面(Vec3 横,Vec3 纵) {
        public Vec3 偏移(int 序号,double 半径) {
            double 角=序号*黄金角,径=半径*sqrt((序号*sqrt(2))%1);
            return 横.scale(cos(角)*径).add(纵.scale(sin(角)*径));
        }
    }

    /** 将上一截沿转弯的最短旋转带到下一截。连续转向时不会因为换参考轴而翻面。 */
    public 截面 沿线(截面 上一截,Vec3 方向) {
        if(this==圆面 || 方向.lengthSqr()<1e-12) return 上一截;
        var 切向=方向.normalize();
        var 原向=上一截.横.cross(上一截.纵);
        double 分母=1+原向.dot(切向);
        var 横=上一截.横;
        if(分母>1e-8) 横=横.subtract(原向.add(切向).scale(横.dot(切向)/分母));
        var 纵=切向.cross(横).normalize();
        return new 截面(纵.cross(切向),纵);
    }
}
