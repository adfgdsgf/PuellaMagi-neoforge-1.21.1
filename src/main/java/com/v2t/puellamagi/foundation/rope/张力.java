package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.foundation.physics.弹性约束;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 所有接触共用同一条线长约束。先求未限幅张力、判定材料断裂，再分配冲量。 */
public record 张力(double 弹性模量, double 限速, 受拉材料.截面 截面) {
    /** 同材质并股相当于并联，接长相当于串联。刚度随截面增大，随放出的自然长度减小。 */
    private 弹性约束 弹性(double length) {
        double stiffness = 截面.刚度(弹性模量,length);
        return new 弹性约束(stiffness, Math.sqrt(stiffness), 限速);
    }

    public record 端(Vec3 位置, Vec3 速度, double 逆质量) {}
    public record 侧压(受载路径.受力点 点, Vec3 速度, double 逆质量) {
        // 端点和全部弯折点各贡献一次长度梯度，不能在此再次扣除线的扫速。
        double 长度变化率() { return 速度.dot(点.方向()) * 点.伸长率(); }
        double 响应() { return 逆质量 * 点.伸长率(); }
    }
    public record 结果(Vec3 起点增速, Vec3 终点增速, List<线体接触> 接触, double 拉力, boolean 断裂) {
        public List<Vec3> 侧向增速() { return 接触.stream().map(线体接触::增速).toList(); }
    }

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length) {
        return 求解(a, b, pivots, length, List.of(), 0);
    }

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length, List<侧压> loads, double reelSpeed) {
        return 求解(a,b,pivots,length,loads,reelSpeed,绳摆.静止);
    }

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length, List<侧压> loads, double reelSpeed, 绳摆 swing) {
        var spring = 弹性(length);
        double stretch = 绕线路径.长度(a.位置, b.位置, pivots) - length;
        Vec3 da = (pivots.isEmpty() ? b.位置 : pivots.getFirst()).subtract(a.位置).normalize();
        Vec3 db = (pivots.isEmpty() ? a.位置 : pivots.getLast()).subtract(b.位置).normalize();
        double va = a.速度.dot(da), vb = b.速度.dot(db);
        double geometryRate = -va - vb;
        double inverseMass = a.逆质量 + b.逆质量;
        for (var side : loads) {
            geometryRate += side.长度变化率();
            inverseMass += side.响应() * side.点.伸长率();
        }
        double radial = Math.max(spring.拉力(stretch,geometryRate + reelSpeed),swing.径向修正());
        double tension = Math.hypot(Math.max(radial,swing.向心负荷()),swing.切向力());
        if (截面.断裂(tension)) return new 结果(Vec3.ZERO, Vec3.ZERO, List.of(), tension, true);

        double impulse = spring.冲量(radial, inverseMass);
        List<线体接触> contacts = List.of();
        if (!loads.isEmpty()) {
            var sample = new 线体接触.采样(a,b,pivots,loads);
            var results = new java.util.ArrayList<线体接触>(loads.size());
            double prefixRate = -va;
            for (var load : loads) {
                var point = load.点();
                var motion = sample.运动(load,prefixRate,geometryRate,reelSpeed);
                double speed = spring.增速(impulse,load.响应(),-motion.法向速度());
                results.add(new 线体接触(point,sample.位置(point),motion,
                        radial*point.伸长率(),point.方向().scale(-speed)));
                prefixRate += load.长度变化率();
            }
            contacts = List.copyOf(results);
        }
        return new 结果(da.scale(spring.增速(impulse, a.逆质量, va)),
                db.scale(spring.增速(impulse, b.逆质量, vb)).add(swing.切向增速()), contacts, tension, false);
    }
}
