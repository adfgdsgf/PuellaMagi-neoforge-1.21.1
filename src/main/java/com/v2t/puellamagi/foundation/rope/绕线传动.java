package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.Vec3;

/** 主动驱动经绕点传递时的损失。只计算固定接触，实体接触弧仍由张力求解。 */
public final class 绕线传动 {
    private 绕线传动() {}

    /**
     * 以绞盘摩擦的指数衰减近似有效行程。将每个棱角视作一小段圆弧。
     * 单位张力下，沿弧累计的法向荷载为转角，向外的支撑合力为入向减出向。
     * 将甩动方向在支撑合力上的投影用作卸载量，向内压时增加负荷。
     * 各弯独立累加，反向弯曲可以抵消方向偏好，但不会抵消摩擦。
     */
    public static double 有效行程(受载路径 path, Vec3 drive, double friction) {
        double stroke = drive.length();
        if (stroke == 0 || friction <= 0 || path.地形索引().isEmpty()) return stroke;
        return stroke * Math.exp(-friction * 接触转角(path,drive.scale(1 / stroke)));
    }

    /** 无主动驱动时取纯几何转角。 */
    public static double 接触转角(受载路径 path, Vec3 direction) {
        double load = 0;
        for (int index : path.地形索引()) {
            var pivot = path.点(index);
            var in = pivot.subtract(path.点(index - 1)).normalize();
            var out = path.点(index + 1).subtract(pivot).normalize();
            double angle = Math.atan2(in.cross(out).length(), in.dot(out));
            if (angle == 0) continue;
            double lift = direction.dot(in.subtract(out));
            load += Math.max(0, angle - lift);
        }
        return load;
    }
}
