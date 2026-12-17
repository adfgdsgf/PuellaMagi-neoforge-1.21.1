package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.Vec3;

/** 断裂瞬间的初始条件。轴向释放已有拉伸，横向冲击只使用到达断裂前尚可吸收的功。 */
public record 断裂运动(double 回弹, Vec3 压入, double 作用长度) {
    public static final 断裂运动 静止 = new 断裂运动(0,Vec3.ZERO,1);

    public static 断裂运动 释放(受拉材料.截面 section, double tension, double modulus, double maxSpeed,
                            Vec3 normal, double span) {
        // 以单位截面、单位长度的材料质量为一。两断头共同分担同一截面的能量。
        double total = section.剩余弹性功(modulus,1,0);
        double impact = section.剩余弹性功(modulus,1,tension);
        double speed = Math.min(maxSpeed,Math.sqrt(total/section.面积()));
        double fraction = impact/total;
        return new 断裂运动(speed*Math.sqrt(1-fraction),normal.scale(speed*Math.sqrt(fraction)),span);
    }

    double 影响(double distance) {
        return distance==0 ? 1 : 作用长度<=0 ? 0 : Math.exp(-distance/作用长度);
    }
}
