package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 一步内相对无支撑运动的速度变化。只供动作反馈采样，不反写实体速度。 */
public record 支撑负荷(double 切向,double 法向) {
    public static final 支撑负荷 无=new 支撑负荷(0,0);

    public static 支撑负荷 测量(Vec3 前速,Vec3 现速,double 质量,double 切向保留,boolean 前接触,boolean 现接触) {
        if(!前接触 && !现接触) return 无;
        double 留=Math.clamp(切向保留,0,1);
        var 差=现速.subtract(前速.multiply(留,1,留));
        // 只取支撑面推回物体的部分，静止时的恒定承重不产生脉冲。
        return new 支撑负荷(差.horizontalDistance()*质量,Math.max(0,差.y)*质量);
    }
    public double 冲量() {return Math.hypot(切向,法向);}
}
