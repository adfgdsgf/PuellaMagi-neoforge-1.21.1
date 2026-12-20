package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.拉伸曲线;
import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.foundation.physics.弹性碰撞;

/** 一根绳的不可变物性。截面面积以单股为单位，线密度和半径按实际截面换算。 */
public record 绳材(受拉材料.截面 截面, double 单位半径, double 弹性模量, double 单位线密度,
                 double 绕线摩擦, 弹性碰撞 碰撞) {
    public 绳材 {
        if (截面 == null || 碰撞 == null || !(截面.面积() > 0 && 单位半径 > 0 && 弹性模量 > 0
                && 单位线密度 > 0 && 绕线摩擦 >= 0 && Double.isFinite(截面.面积()+单位半径+弹性模量+单位线密度+绕线摩擦)))
            throw new IllegalArgumentException("Invalid rope properties");
    }

    public double 半径() { return 截面.半径(单位半径); }
    public double 线密度() { return 单位线密度 * 截面.面积(); }
    public double 抗拉刚度() { return 弹性模量 * 截面.面积(); }
    /** 等效实心圆截面，EI = EA · r² / 4。沿用实际股数对应的半径和轴向刚度。 */
    public double 抗弯刚度() { return 抗拉刚度()*半径()*半径()/4; }
    /** 弯曲影响长度。张力收紧转弯，松线由自重和抗弯刚度确定尺度，最小取截面半径。 */
    public double 弯曲长度(double tension) {
        double rigidity=抗弯刚度();
        double gravity=Math.cbrt(rigidity/(线密度()*线形.重力));
        return Math.max(半径(),Math.sqrt(rigidity/(Math.max(0,tension)+gravity*线密度()*线形.重力)));
    }

    public double 刚度(double length) { return 截面.刚度(弹性模量,length); }
    public double 储能(double rest, double span) { return 截面.弹性势能(弹性模量,rest,span); }
    public 拉伸曲线 曲线() { return 截面.曲线(弹性模量); }
    public double 剩余功(double length,double force) { return 曲线().剩余功(length,force,0); }
    public 张力 约束(double speedLimit) { return new 张力(弹性模量,speedLimit,截面); }
}
