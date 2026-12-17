package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/**
 * 单个物体在一刻内受到的线性约束。长度梯度 g 将物体位移映射到各自伸长，
 * K = Σ k·g·gᵀ。任意方向 n 上的刚度为 nᵀKn，正交的支撑不分走该方向的负荷。
 */
public final class 并联支撑 {
    private double xx, yy, zz, xy, xz, yz;

    public void 加入(Vec3 g, double stiffness) {
        xx += stiffness*g.x*g.x;
        yy += stiffness*g.y*g.y;
        zz += stiffness*g.z*g.z;
        xy += stiffness*g.x*g.y;
        xz += stiffness*g.x*g.z;
        yz += stiffness*g.y*g.z;
    }

    public double 份额(Vec3 g, double stiffness) {
        double norm = g.lengthSqr();
        double projection = xx*g.x*g.x + yy*g.y*g.y + zz*g.z*g.z
                + 2*(xy*g.x*g.y + xz*g.x*g.z + yz*g.y*g.z);
        return projection > 0 ? Math.min(1,stiffness*norm*norm/projection) : 1;
    }
}
