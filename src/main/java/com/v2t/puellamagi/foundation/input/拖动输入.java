package com.v2t.puellamagi.foundation.input;

import net.minecraft.world.phys.Vec3;

/** 力度由技能按所需坐标系读取。手势可另带每刻转过的弧度，供受力端换算线速度。 */
public record 拖动输入(Vec3 力度, double 转角, double 响应) {
    public static final 拖动输入 空 = new 拖动输入(Vec3.ZERO);

    public 拖动输入(Vec3 force) { this(force, 0); }
    public 拖动输入(Vec3 force, double angle) { this(force, angle, 0); }

    public boolean 有效() {
        double magnitude = 力度.length();
        return magnitude > 0 && magnitude <= Math.nextUp(1.0) && 转角 >= 0 && 转角 <= Math.PI
                && 响应 >= 0 && 响应 <= 1;
    }
}
