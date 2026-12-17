package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.并联支撑;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 同一刻的约束按共用的可动物体划分。只有同组的线会在断裂后重算。 */
public final class 联合张力 {
    private final List<受载> 全部 = new ArrayList<>();
    private final Map<Integer,耦合方向> 物体 = new HashMap<>();

    /** 只要共享一个运动分量就属于同一组。每个物体最多保留三个正交基向量。 */
    private static final class 耦合方向 {
        private record 基(Vec3 方向, 受载 来源) {}
        private final List<基> 轴 = new ArrayList<>(3);

        void 登记(受载 item, Vec3 gradient) {
            var rest = gradient;
            for (var basis : 轴) {
                double component = rest.dot(basis.方向);
                if (Math.abs(component) <= 1e-12) continue;
                item.根().父 = basis.来源.根();
                rest = rest.subtract(basis.方向.scale(component));
            }
            double norm = rest.length();
            if (norm > 1e-12 && 轴.size() < 3) 轴.add(new 基(rest.scale(1/norm),item));
        }
    }

    public 受载 登记(张力.约束 sample, double previous) {
        return 登记(sample,previous,0);
    }

    public 受载 登记(张力.约束 sample, double previous, double arrival) {
        if (!(arrival >= 0 && arrival <= 1)) throw new IllegalArgumentException("Invalid contact time");
        var item = new 受载(sample, previous, arrival);
        全部.add(item);
        sample.支撑((id,g) -> 物体.computeIfAbsent(id,k -> new 耦合方向()).登记(item,g));
        return item;
    }

    public void 求解() {
        var groups = new HashMap<受载,List<受载>>();
        for (var item : 全部) groups.computeIfAbsent(item.根(), k -> new ArrayList<>()).add(item);
        groups.values().forEach(联合张力::分担);
        物体.clear();
        全部.clear();
    }

    private static void 分担(List<受载> group) {
        group.sort(java.util.Comparator.comparingDouble(item -> item.首触));
        var delta = new HashMap<Integer,Vec3>();
        var active = new ArrayList<受载>();
        int next = 0;
        double time = group.getFirst().首触;
        while (next < group.size() || !active.isEmpty()) {
            if (active.isEmpty()) time = group.get(next).首触;
            while (next < group.size() && group.get(next).首触 <= time) active.add(group.get(next++));
            var bodies = new HashMap<Integer,并联支撑>();
            for (var item : active) {
                item.当前 = item.初始.更新(delta);
                item.当前.支撑((id,g) -> bodies.computeIfAbsent(id,k -> new 并联支撑()).加入(g,item.当前.刚度()));
            }
            double arrival = next == group.size() ? 1 : group.get(next).首触;
            double untilContact = time == 1 ? 1 : (arrival-time)/(1-time);
            double fraction = untilContact;
            for (var item : active) fraction = Math.min(fraction,item.预测(bodies));

            // 从当前时刻到下一次接触或断裂只积分一次。段内同速采样，段末才合并所有增量。
            double duration = (1-time)*fraction;
            for (var item : active) item.推进(duration,fraction);
            if (fraction == 1 && next == group.size()) return;
            time = fraction == untilContact ? arrival : Math.min(arrival,time + duration);
            active.removeIf(item -> item.结果.断裂());
            delta.clear();
            for (int i=0;i<next;i++) {
                var item = group.get(i);
                item.初始.记录(item.结果,delta);
            }
        }
    }

    public static final class 受载 {
        private final 张力.约束 初始;
        private final double 首触;
        private 受载 父 = this;
        private 张力.约束 当前;
        private 张力.载荷 预测;
        private 张力.结果 结果;
        private double 起始拉力, 份额, 断裂比例;

        private 受载(张力.约束 sample, double previous, double arrival) {
            首触 = arrival;
            初始 = sample;
            起始拉力 = previous;
        }

        private 受载 根() {
            var node = this;
            while (node.父 != node) {
                node.父 = node.父.父;
                node = node.父;
            }
            return node;
        }

        private double 预测(Map<Integer,并联支撑> bodies) {
            // 同一根绳只有一份轴向张力。取共享接触中约束最强的一处，避免沿线重复扣减。
            份额 = 1;
            当前.支撑((id,g) -> 份额 = Math.min(份额,bodies.get(id).份额(g,当前.刚度())));
            预测 = 当前.载荷(份额);
            double limit = 当前.极限();
            if (预测.拉力() < limit) 断裂比例 = Double.POSITIVE_INFINITY;
            else if (起始拉力 >= limit) 断裂比例 = 0;
            else 断裂比例 = (limit - 起始拉力) / (预测.拉力() - 起始拉力);
            return 断裂比例;
        }

        private void 推进(double duration, double fraction) {
            // 以两次张力采样间的线性变化估计断裂时间，积分至断裂处。剩余时间不再使用这段冲量。
            boolean broken = 断裂比例 <= fraction;
            double end = broken ? 当前.极限() : 起始拉力 + fraction * (预测.拉力() - 起始拉力);
            double scale = duration;
            if ((fraction < 1 || broken) && 预测.拉力() > 起始拉力)
                scale *= (起始拉力 + end) / (2 * 预测.拉力());
            结果 = 当前.响应(预测).累积(结果,scale,end,broken);
            起始拉力 = end;
        }

        public 张力.结果 结果() {
            if (结果 == null) throw new IllegalStateException("Constraints have not been solved");
            return 结果;
        }
    }
}
