package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** 以相同序号稳定取样。手势预览、加宽和回退均不会使笔画重新随机散布。 */
public enum 笔形 {
    圆面 {
        @Override double 纵深(int 序号) {return 0;}
    },
    球体 {
        @Override double 纵深(int 序号) {return 2*((序号*sqrt(3)+.5)%1)-1;}
    };

    private static final double 黄金角=PI*(3-sqrt(5));
    abstract double 纵深(int 序号);

    public Vec3 偏移(int 序号,double 半径) {
        double 角=序号*黄金角,径=半径*sqrt((序号*sqrt(2))%1);
        double 深=纵深(序号),横=径*sqrt(1-深*深);
        return new Vec3(cos(角)*横,sin(角)*横,深*径);
    }
}
