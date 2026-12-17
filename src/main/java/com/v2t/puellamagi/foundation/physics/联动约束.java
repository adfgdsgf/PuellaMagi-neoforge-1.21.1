package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 同一时间段内共享物体的一组单向弹性约束。输入为各自独立响应产生的速度变化。
 * 正拉力只能阻止进一步伸长。求解只修正本段新增的相对运动，不重新施加已有冲量。
 */
public final class 联动约束 {
    private static final int 最大迭代轮数 = 64;
    private static final double 冲量容差 = 1e-11;
    private final Map<Integer,节点> 物体 = new HashMap<>();
    private final List<约束> 各项 = new ArrayList<>();

    private static final class 节点 {
        Vec3 增速 = Vec3.ZERO;
    }

    private record 分量(节点 物体, Vec3 拉向, double 逆质量) {
        double 伸长率() { return -拉向.dot(物体.增速); }
        void 施加(double impulse) {
            物体.增速 = 物体.增速.add(拉向.scale(impulse * 逆质量));
        }
    }

    public void 输入(int id, Vec3 delta) {
        if (id == 0 || delta.lengthSqr() == 0) return;
        var body = 物体.computeIfAbsent(id,key -> new 节点());
        body.增速 = body.增速.add(delta);
    }

    public 约束 登记(double stiffness, double closingSpeed, double capacity, double duration) {
        var row = new 约束(stiffness,closingSpeed,capacity,duration);
        各项.add(row);
        return row;
    }

    public final class 约束 {
        private final List<分量> 方向 = new ArrayList<>(2);
        private final double 刚度, 收拢速度, 额度, 时长;
        private double 响应, 冲量;

        private 约束(double stiffness, double closingSpeed, double capacity, double duration) {
            刚度 = stiffness;
            // 共享速度记录的是整刻增量，保留实际的接触时长用于还原剩余行程。
            收拢速度 = closingSpeed / duration;
            额度 = capacity;
            时长 = duration;
        }

        public void 连接(int id, Vec3 axis, double inverseMass) {
            if (inverseMass <= 0 || axis.lengthSqr() == 0) return;
            var node = id == 0 ? new 节点() : 物体.computeIfAbsent(id,key -> new 节点());
            方向.add(new 分量(node,axis,inverseMass));
            响应 += axis.lengthSqr()*inverseMass;
        }

        /** Δx ≈ Δv·dt，附加拉力 kΔx。扣除收拢速度后仅保留正伸长。 */
        public double 拉力() {
            return 刚度 * 时长 * 时长 * Math.max(0,剩余伸长率());
        }

        private double 剩余伸长率() {
            double rate = -收拢速度;
            for (var part : 方向) rate += part.伸长率();
            return rate;
        }

        public double 冲量() { return 冲量; }

        private double 修正() {
            // 对当前行隐式求解。只把相邻两次解的差额写回共享速度。
            double scale = 刚度 * 时长 * 时长;
            double rate = 冲量 * 响应 + 剩余伸长率();
            double next = Math.clamp(scale * rate / (1 + scale * 响应),0,额度);
            double change = next - 冲量;
            if (change == 0) return 0;
            冲量 = next;
            for (var part : 方向) part.施加(change);
            return Math.abs(change);
        }
    }

    /** 对称投影迭代。按冲量残差提前结束，极端刚性闭环也要限制单刻工作量。 */
    public void 求解() {
        if (物体.isEmpty()) return;
        for (int pass = 0; pass < 最大迭代轮数; pass++) {
            double error = 0;
            for (var row : 各项) error = Math.max(error,row.修正());
            if (error <= 冲量容差) return;
            for (var row : 各项.reversed()) row.修正();
        }
    }
}
