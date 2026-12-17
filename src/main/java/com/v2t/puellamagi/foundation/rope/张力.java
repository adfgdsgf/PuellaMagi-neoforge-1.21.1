package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.foundation.physics.弹性约束;
import com.v2t.puellamagi.foundation.physics.接触运动;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 所有接触共用同一条线长约束。先求未限幅张力、判定材料断裂，再分配冲量。 */
public record 张力(double 弹性模量, double 限速, 受拉材料.截面 截面) {
    /** 同材质并股相当于并联，接长相当于串联。刚度随截面增大，随放出的自然长度减小。 */
    private 弹性约束 弹性(double length) {
        double stiffness = 截面.刚度(弹性模量,length);
        return new 弹性约束(stiffness, Math.sqrt(stiffness), 限速);
    }

    public record 端(Vec3 位置, Vec3 速度, double 逆质量) {}
    public record 侧压(Vec3 方向, double 伸长率, Vec3 速度, double 逆质量) {
        double 速率() { return 接触运动.计算(速度, Vec3.ZERO, 方向).法向速度(); }
        double 响应() { return 逆质量 * 伸长率; }
    }
    public record 结果(Vec3 起点增速, Vec3 终点增速, List<Vec3> 侧向增速, double 拉力, boolean 断裂) {}

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length) {
        return 求解(a, b, pivots, length, List.of(), 0);
    }

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length, List<侧压> loads, double reelSpeed) {
        var spring = 弹性(length);
        double stretch = 绕线路径.长度(a.位置, b.位置, pivots) - length;
        Vec3 da = (pivots.isEmpty() ? b.位置 : pivots.getFirst()).subtract(a.位置).normalize();
        Vec3 db = (pivots.isEmpty() ? a.位置 : pivots.getLast()).subtract(b.位置).normalize();
        double va = a.速度.dot(da), vb = b.速度.dot(db);
        double rate = reelSpeed - va - vb;
        double inverseMass = a.逆质量 + b.逆质量;
        for (var side : loads) {
            rate += side.速率() * side.伸长率;
            inverseMass += side.响应() * side.伸长率;
        }
        double tension = spring.拉力(stretch, rate);
        if (截面.断裂(tension)) return new 结果(Vec3.ZERO, Vec3.ZERO, List.of(), tension, true);

        double impulse = spring.冲量(tension, inverseMass);
        var lateral = new ArrayList<Vec3>(loads.size());
        for (var side : loads) {
            lateral.add(side.方向.scale(-spring.增速(impulse, side.响应(), -side.速率())));
        }
        return new 结果(da.scale(spring.增速(impulse, a.逆质量, va)),
                db.scale(spring.增速(impulse, b.逆质量, vb)), List.copyOf(lateral), tension, false);
    }
}
