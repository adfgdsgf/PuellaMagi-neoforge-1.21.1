package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.并联支撑;
import com.v2t.puellamagi.foundation.physics.可用功;
import com.v2t.puellamagi.foundation.physics.联动约束;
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

    /** 一次释放同一物体的所有支线共用一份功。每刻创建，储能跨刻保留。 */
    public static final class 释放源 {
        private final int id;
        private final Vec3 速度;
        private final double 逆质量;
        private final 可用功 储能;
        private final boolean 主动;
        public boolean 主动() { return 主动; }
        private 受载 首条;
        private Vec3 合计 = Vec3.ZERO;
        private double 比例;

        public 释放源(int id, Vec3 velocity, double inverseMass, 可用功 energy) {
            this(id,velocity,inverseMass,energy,true);
        }

        public 释放源(int id, Vec3 velocity, double inverseMass, 可用功 energy, boolean active) {
            主动 = active;
            this.id = id;
            速度 = velocity;
            逆质量 = inverseMass;
            储能 = energy;
        }

        private Vec3 当前速度(Map<Integer,Vec3> delta) {
            return 速度.add(delta.getOrDefault(id,Vec3.ZERO));
        }
    }

    public 受载 登记(张力.约束 sample, double previous, double arrival) {
        return 登记(sample,previous,arrival,null);
    }

    public 受载 登记(张力.约束 sample, double previous, double arrival, 释放源 source) {
        if (!(arrival >= 0 && arrival <= 1)) throw new IllegalArgumentException("Invalid contact time");
        var item = new 受载(sample, previous, arrival);
        if (source != null) {
            item.来源 = source;
            if (source.首条 == null) source.首条 = item;
            else item.父 = source.首条.根();
        }
        全部.add(item);
        sample.关联((id,g) -> 物体.computeIfAbsent(id,k -> new 耦合方向()).登记(item,g));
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
        var sources = group.stream().map(item -> item.来源).filter(java.util.Objects::nonNull).distinct().toList();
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
            for (var item : active) item.预载(bodies);
            if (!sources.isEmpty()) {
                for (var source : sources) {
                    source.比例 = source.储能.比例(source.当前速度(delta),source.合计.scale(arrival-time),source.逆质量);
                    source.合计 = Vec3.ZERO;
                }
                for (var item : active) if (item.来源 != null)
                    item.预测 = item.预测.限制(item.来源.比例);
            }
            if (active.size() > 1 && arrival > time) 联算(active,arrival-time);
            double fraction = untilContact;
            for (var item : active) fraction = Math.min(fraction,item.预测断裂());

            // 从当前时刻到下一次接触或断裂只积分一次。段内同速采样，段末才合并所有增量。
            double duration = (1-time)*fraction;
            for (var item : active) item.推进(duration,fraction);
            for (var source : sources) {
                source.储能.取用(source.当前速度(delta),source.合计,source.逆质量);
                source.合计 = Vec3.ZERO;
            }
            if (fraction == 1 && next == group.size()) return;
            time = fraction == untilContact ? arrival : Math.min(arrival,time + duration);
            active.removeIf(item -> item.结果.断裂());
            delta.clear();
            for (int i=0;i<next;i++) {
                var item = group.get(i);
                item.初始.记录(item.结果,(id,v) -> delta.merge(id,v,Vec3::add));
            }
        }
    }

    /** 同刻所有驱动先合到共享节点。试算不直接改实体，传入的张力也参加本段的断裂预测。 */
    private static void 联算(List<受载> active,double duration) {
        var network = new 联动约束();
        for (var item : active) {
            item.当前.输入(item.预测,network::输入);
            item.联动 = item.当前.连接(network,item.预测,duration);
        }
        network.求解();
        for (var item : active) {
            item.预测 = item.当前.联算(item.预测,item.联动);
            item.联动 = null;
        }
    }

    public static final class 受载 {
        private final 张力.约束 初始;
        private final double 首触;
        private 受载 父 = this;
        private 张力.约束 当前;
        private 张力.载荷 预测;
        private 联动约束.约束 联动;
        private 释放源 来源;
        private Vec3 原始增速;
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

        private void 预载(Map<Integer,并联支撑> bodies) {
            // 同一根绳只有一份轴向张力。取共享接触中约束最强的一处，避免沿线重复扣减。
            份额 = 1;
            当前.支撑((id,g) -> 份额 = Math.min(份额,bodies.get(id).份额(g,当前.刚度())));
            预测 = 当前.载荷(份额);
            if (来源 != null) {
                原始增速 = 当前.端点增速(来源.id,预测);
                来源.合计 = 来源.合计.add(原始增速);
            }
        }

        private double 预测断裂() {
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
            // 先限制源的出功，再通过已连接的线重新分配。扣款与本段实际作用时间一致。
            if (来源 != null) 来源.合计 = 来源.合计.add(原始增速.scale(来源.比例*scale));
            结果 = 当前.响应(预测).累积(结果,scale,end,broken);
            起始拉力 = end;
        }

        public 张力.结果 结果() {
            if (结果 == null) throw new IllegalStateException("Constraints have not been solved");
            return 结果;
        }
    }
}
