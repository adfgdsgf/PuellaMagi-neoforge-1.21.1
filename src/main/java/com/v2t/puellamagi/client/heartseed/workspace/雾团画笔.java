package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** 操作者的笔尖只决定本次扫过的范围，魔力实际扩散和取点范围由分布本身决定。 */
final class 雾团画笔 {
    private static final double 默认半径=8,最小半径=.5;
    private double 半径=默认半径;

    double 半径() {return 半径;}

    void 调整(double 刻度) {
        if(!Double.isFinite(刻度)) return;
        半径=clamp(半径*pow(2,刻度/4),最小半径,魔力分布.空间半径);
    }

    double 步长() {return min(半径,魔力分布.扩散半径)/2;}

    魔力分布.笔点 记录(Vec3 点) {
        return new 魔力分布.笔点(点,半径);
    }

    double 带动(double 距离平方) {
        return 衰减(距离平方/(半径*半径));
    }

    static double 衰减(double 径比平方) {
        double 余=max(0,1-径比平方);
        return 余*余;
    }
}
