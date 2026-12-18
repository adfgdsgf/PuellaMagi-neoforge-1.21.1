package com.v2t.puellamagi.foundation.physics;

/** 局部接触的简化切入模型。单位宽度的实际法向载荷必须足以压入表面，
 * 只有超过压入阻力的那部分接触功用于切开。输入均为已完成分担的单个接触。 */
public record 接触切入(double 深度,double 功) {
    public static final 接触切入 无 = new 接触切入(0,0);

    public static 接触切入 计算(double width,double resistance,double normalForce,
                               double approach,double impulse,double mass) {
        double required = width * resistance;
        if (!(normalForce > required && approach > 0 && impulse > 0 && mass > 0)) return 无;
        // 反弹阶段的冲量不再切入。相对速度逐渐减到零，最多消耗本次法向动能。
        double loading = Math.min(impulse,mass*approach);
        double work = loading*(approach-.5*loading/mass);
        return 由接触功(width,resistance,normalForce,work,approach);
    }

    public static 接触切入 由接触功(double width,double resistance,double force,double work,double travel) {
        double excess = force-width*resistance;
        if (!(width>0 && resistance>=0 && excess>0 && work>0 && travel>0)) return 无;
        double depth = Math.min(travel,work/force) * (excess/force);
        return new 接触切入(depth,depth*force);
    }
}
