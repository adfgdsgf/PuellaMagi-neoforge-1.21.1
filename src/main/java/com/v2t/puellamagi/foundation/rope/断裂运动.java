package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.Vec3;

/** 断裂瞬间的初始条件。轴向释放已有拉伸，横向冲击只使用到达断裂前尚可吸收的功。 */
public record 断裂运动(double 回弹, Vec3 压入, double 作用长度, java.util.Optional<绳材> 材料) {
    public 断裂运动(double rebound,Vec3 impulse,double span) {
        this(rebound,impulse,span,java.util.Optional.empty());
    }
    public static final 断裂运动 静止 = new 断裂运动(0,Vec3.ZERO,1);

    public static 断裂运动 释放(绳材 rope,double tension,double maxSpeed,Vec3 normal,double span) {
        var section=rope.截面();
        double modulus=rope.弹性模量();
        // 单位长度可释放的弹性功与同一段的实际质量决定断口速度。
        double total = section.剩余弹性功(modulus,1,0);
        double impact = section.剩余弹性功(modulus,1,tension);
        double speed = Math.min(maxSpeed,Math.sqrt(total/rope.线密度())*rope.碰撞().轻载恢复系数());
        double fraction = total>0 ? Math.clamp(impact/total,0,1) : 0;
        return new 断裂运动(speed*Math.sqrt(1-fraction),normal.scale(speed*Math.sqrt(fraction)),span,java.util.Optional.of(rope));
    }

    double 影响(double distance) {
        return distance==0 ? 1 : 作用长度<=0 ? 0 : Math.exp(-distance/作用长度);
    }
}
