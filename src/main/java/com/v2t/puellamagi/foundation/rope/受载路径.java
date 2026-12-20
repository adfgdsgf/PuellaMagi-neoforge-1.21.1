package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;

/** 固定支点分隔跨段。每跨沿轴排序后求满足各受压面约束的最短折线，未碰到绷紧路径的物体不受力。 */
public record 受载路径(List<Vec3> 支点, List<受力点> 受力, List<线形> 跨段, List<Integer> 地形索引) {
    /** 索引按含两个端点的完整路径计。每段接触弧只交给动力学一次。 */
    public record 受力点(横向接触 接触, Vec3 方向, double 伸长率, double 中心里程,
                      int 首点, int 末点, Vec3 入向, Vec3 出向) {
        public 张力.侧压 侧压(Vec3 velocity, double inverseMass) {
            return new 张力.侧压(this,velocity,inverseMass);
        }

        public Vec3 切向() {
            var along = 入向.add(出向);
            return along.subtract(方向.scale(along.dot(方向))).normalize();
        }
    }

    public 受载路径 {
        支点 = List.copyOf(支点);
        受力 = List.copyOf(受力);
        跨段 = List.copyOf(跨段);
        地形索引 = List.copyOf(地形索引);
    }

    /** 未发生侧压也保留各跨的实际位置，下一刻可以检测线本身的扫动。 */
    public static 受载路径 空载(Vec3 start, Vec3 end, List<Vec3> terrain) {
        var spans = new ArrayList<线形>(terrain.size()+1);
        for (int i=0;i<=terrain.size();i++) {
            var span = 横向接触.跨段.取(start,end,terrain,i);
            spans.add(new 线形(List.of(span.a(),span.b())));
        }
        var indices = terrain.isEmpty() ? List.<Integer>of()
                : java.util.stream.IntStream.rangeClosed(1,terrain.size()).boxed().toList();
        return new 受载路径(terrain,List.of(),spans,indices);
    }

    public Vec3 起点() { return 跨段.getFirst().点().getFirst(); }
    public Vec3 终点() { return 跨段.getLast().点().getLast(); }

    public List<Vec3> 点列() {
        return 点列(支点);
    }

    public List<Vec3> 点列(List<Vec3> inside) {
        var points = new ArrayList<Vec3>(inside.size()+2);
        points.add(起点());
        points.addAll(inside);
        points.add(终点());
        return points;
    }

    /** 受力索引仍指向最短承力路径，下一刻的接触跟踪则要从实际材料所在处开始。 */
    public 受载路径 铺设(List<Vec3> material, List<Integer> turns) {
        if (material.size()==支点.size()+2 && (turns.isEmpty() || material.equals(点列()))) return this;
        var shapes = new ArrayList<线形>(跨段.size());
        int begin=0,index=-1;
        for (int i=0;i<跨段.size()-1;i++) {
            index+=跨段.get(i).点().size()-1;
            int end=turns.get(index);
            shapes.add(new 线形(material.subList(begin,end+1)));
            begin=end;
        }
        shapes.add(new 线形(material.subList(begin,material.size())));
        return new 受载路径(支点,受力,shapes,地形索引);
    }

    /** 里程、受力弧和地形索引都以含首尾端点的路径计。 */
    public Vec3 点(int index) {
        if (index == 0) return 起点();
        if (index == 支点.size() + 1) return 终点();
        return 支点.get(index - 1);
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
        private int 首点, 末点;
        private Vec3 入向, 出向;
        void 累计(int index, Vec3 incoming, Vec3 outgoing, Vec3 gradient, double distance) {
            if (入向 == null) {
                首点 = index;
                入向 = incoming;
            }
            末点 = index;
            出向 = outgoing;
            double magnitude = gradient.length();
            合力 = 合力.add(gradient);
            权重 += magnitude;
            加权里程 += distance * magnitude;
        }

        受力点 结算(横向接触 contact) {
            return new 受力点(contact, 合力.normalize(), 合力.length(), 加权里程 / 权重, 首点, 末点, 入向, 出向);
        }
    }

    /** 先求实体约束，再为受压后的每一段求地形绕行。任一段无解时由上层决定如何释放整条约束。 */
    public static Optional<受载路径> 求解(Vec3 start, Vec3 end, List<Vec3> terrain,
                                      List<横向接触> contacts, IntFunction<AABB> boxes, 碰撞场景 world) {
        if (contacts.isEmpty()) return Optional.of(空载(start,end,terrain));
        var shapes = new ArrayList<线形>();
        var points = new ArrayList<Vec3>();
        var fixed = new ArrayList<Integer>();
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
                if (node.来源() == null) {
                    fixed.add(points.size());
                    continue;
                }
                var outgoing = next.subtract(at).normalize();
                var gradient = incoming.subtract(outgoing).multiply(1, 0, 1);
                if (gradient.dot(node.法向()) > 1e-8)
                    loads.computeIfAbsent(node.来源(), ignored -> new 接触弧())
                            .累计(points.size(),incoming,outgoing,gradient,distance);
            }
            line.add(span.b());
            shapes.add(new 线形(line));
            distance += prev.distanceTo(span.b());
            if (i < terrain.size()) {
                points.add(span.b());
                fixed.add(points.size());
            }
        }
        return Optional.of(new 受载路径(points, loads.entrySet().stream()
                .map(entry -> entry.getValue().结算(entry.getKey())).filter(c -> c.伸长率 > 1e-4).toList(), shapes, fixed));
    }

}
