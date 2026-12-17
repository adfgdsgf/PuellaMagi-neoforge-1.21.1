package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;

/** 固定支点分隔跨段。每跨沿轴排序后求满足各受压面约束的最短折线，未碰到绷紧路径的物体不受力。 */
public record 受载路径(List<Vec3> 支点, List<受力点> 受力, List<线形> 跨段) {
    public record 受力点(横向接触 接触, Vec3 方向, double 伸长率, double 中心里程) {
        public 张力.侧压 侧压(Vec3 velocity, double inverseMass) {
            return new 张力.侧压(方向, 伸长率, velocity, inverseMass);
        }
    }

    public 受载路径 {
        支点 = List.copyOf(支点);
        受力 = List.copyOf(受力);
        跨段 = List.copyOf(跨段);
    }

    /** 同一张力下，伸长率最大的受力点承受最大的法向力。没有侧压时由表现层按总长取中点。 */
    public int 主要受力体() {
        return 受力.stream().max(Comparator.comparingDouble(受力点::伸长率))
                .map(point -> point.接触.实体()).orElse(0);
    }

    public double 受力里程(int id) {
        for (var point : 受力) if (point.接触.实体() == id) return point.中心里程;
        return -1;
    }

    /** 汇总同一实体接触弧各点的线长梯度。方向来自真实两侧切线，位置按各点承力加权。 */
    private static final class 接触弧 {
        private Vec3 合力 = Vec3.ZERO;
        private double 权重, 加权里程;
        void 累计(Vec3 gradient, double distance) {
            double magnitude = gradient.length();
            合力 = 合力.add(gradient);
            权重 += magnitude;
            加权里程 += distance * magnitude;
        }

        受力点 结算(横向接触 contact) {
            return new 受力点(contact, 合力.normalize(), 合力.length(), 加权里程 / 权重);
        }
    }

    /** 先求实体约束，再为受压后的每一段求地形绕行。任一段无解时由上层决定如何释放整条约束。 */
    public static Optional<受载路径> 求解(Vec3 start, Vec3 end, List<Vec3> terrain,
                                      List<横向接触> contacts, IntFunction<AABB> boxes, 绕线路径.障碍 world) {
        var shapes = new ArrayList<线形>();
        var points = new ArrayList<Vec3>();
        var loads = new LinkedHashMap<横向接触, 接触弧>();
        double distance = 0;
        for (int i = 0; i <= terrain.size(); i++) {
            var span = 横向接触.跨段.取(start, end, terrain, i);
            var knots = 绷紧路径.求解(span, i, contacts, boxes, world);
            if (knots.isEmpty()) return Optional.empty();
            var nodes = knots.get();
            var line = new ArrayList<Vec3>();
            line.add(span.a());
            Vec3 prev = span.a();
            for (int j = 0; j < nodes.size(); j++) {
                var node = nodes.get(j);
                var at = node.位置();
                var next = j + 1 == nodes.size() ? span.b() : nodes.get(j + 1).位置();
                distance += prev.distanceTo(at);
                points.add(at);
                line.add(at);
                var incoming = at.subtract(prev).normalize();
                prev = at;
                if (node.来源() == null) continue;
                var gradient = incoming.add(at.subtract(next).normalize()).multiply(1, 0, 1);
                if (gradient.dot(node.法向()) > 1e-8)
                    loads.computeIfAbsent(node.来源(), ignored -> new 接触弧()).累计(gradient, distance);
            }
            line.add(span.b());
            shapes.add(new 线形(line));
            distance += prev.distanceTo(span.b());
            if (i < terrain.size()) points.add(span.b());
        }
        return Optional.of(new 受载路径(points, loads.entrySet().stream()
                .map(entry -> entry.getValue().结算(entry.getKey())).filter(c -> c.伸长率 > 1e-4).toList(), shapes));
    }

}
