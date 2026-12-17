package com.v2t.puellamagi.system.heartseed.weave.physics;

import com.v2t.puellamagi.system.physics.受拉材料;
import com.v2t.puellamagi.system.physics.弹性约束;
import com.v2t.puellamagi.system.physics.接触运动;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 所有接触共用同一条线长约束。先求未限幅张力、判定材料断裂，再分配冲量。 */
public record 张力(double 弹性模量, double 限速, 受拉材料.截面 截面) {
    /** 同材质并股相当于并联，接长相当于串联。刚度随截面增大，随放出的自然长度减小。 */
    private 弹性约束 弹性(double length) {
        if (!(length > 0)) throw new IllegalArgumentException("Non-positive rest length");
        double stiffness = 弹性模量 * 截面.面积() / length;
        return new 弹性约束(stiffness, Math.sqrt(stiffness), 限速);
    }

    public record 端(Vec3 位置, Vec3 速度, double 逆质量) {}
    public record 侧压(Vec3 方向, double 伸长率, Vec3 速度, double 逆质量) {
        public static final 侧压 无 = new 侧压(Vec3.ZERO, 0, Vec3.ZERO, 0);
    }
    public record 结果(Vec3 起点增速, Vec3 终点增速, Vec3 侧向增速, double 拉力, boolean 断裂) {}

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length) {
        return 求解(a, b, pivots, length, 侧压.无);
    }

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length, 侧压 side) {
        return 求解(a, b, pivots, length, side, 0);
    }

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length, 侧压 side, double reelSpeed) {
        var spring = 弹性(length);
        double stretch = 绕线路径.长度(a.位置, b.位置, pivots) - length;
        Vec3 da = (pivots.isEmpty() ? b.位置 : pivots.getFirst()).subtract(a.位置).normalize();
        Vec3 db = (pivots.isEmpty() ? a.位置 : pivots.getLast()).subtract(b.位置).normalize();
        double va = a.速度.dot(da), vb = b.速度.dot(db);
        double speed = side.伸长率 == 0 ? 0 : 接触运动.计算(side.速度, Vec3.ZERO, side.方向).法向速度();
        double rate = speed * side.伸长率 - va - vb + reelSpeed;
        double tension = spring.拉力(stretch, rate);
        if (截面.断裂(tension)) return new 结果(Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, tension, true);

        double response = side.逆质量 * side.伸长率;
        double impulse = spring.冲量(tension, a.逆质量 + b.逆质量 + response * side.伸长率);
        return new 结果(da.scale(spring.增速(impulse, a.逆质量, va)),
                db.scale(spring.增速(impulse, b.逆质量, vb)),
                side.方向.scale(-spring.增速(impulse, response, -speed)), tension, false);
    }
}
