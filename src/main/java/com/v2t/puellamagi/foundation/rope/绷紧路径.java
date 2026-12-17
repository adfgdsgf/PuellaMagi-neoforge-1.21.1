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

/** 单跨几何。由受压面选取有效支撑，再依据相邻支撑的公切线铺设接触弧。 */
final class 绷紧路径 {
    private 绷紧路径() {}

    record 节点(double 轴距, Vec3 位置, 横向接触 来源, 横向接触.轮廓 轮廓) {
        static 节点 固定(Vec3 position) { return new 节点(0, position, null, null); }
        Vec3 法向() { return 轮廓 == null ? Vec3.ZERO : 轮廓.方向(); }

        double 切角(节点 other, boolean incoming) {
            if (other.轮廓 == null) return 轮廓.切角(other.位置, 0, incoming);
            double radius = other.轮廓.半径() * 法向().dot(other.法向());
            return 轮廓.切角(other.轮廓.圆心(), radius, incoming);
        }
    }

    /** 同一受力体只形成一段连续接触弧。先确定相邻支撑，再解入、出两条公切线。 */
    private static List<节点> 贴合(横向接触.跨段 span, List<节点> coarse) {
        if (coarse.isEmpty()) return coarse;
        var result = new ArrayList<节点>();
        for (int i = 0; i < coarse.size();) {
            var node = coarse.get(i);
            if (node.来源 == null) {
                result.add(node);
                i++;
                continue;
            }
            int j = i + 1;
            while (j < coarse.size() && node.来源.equals(coarse.get(j).来源)) j++;
            var left = i == 0 ? 节点.固定(span.a()) : coarse.get(i - 1);
            var right = j == coarse.size() ? 节点.固定(span.b()) : coarse.get(j);
            double from = node.切角(left, true);
            double to = node.切角(right, false);
            if (to > from) {
                for (var at : node.轮廓.接触面(from, to))
                    result.add(new 节点(0, at, node.来源, node.轮廓));
            }
            i = j;
        }
        return result;
    }

    /** 每新增地形支撑就重求相邻切线，直到每一段都不穿过方块。 */
    static Optional<List<节点>> 求解(横向接触.跨段 span, int index, List<横向接触> contacts,
                                    IntFunction<AABB> boxes, 碰撞场景 world) {
        var supports = 绷紧(span, index, contacts, boxes);
        int terrain = 0;
        while (true) {
            var fitted = 贴合(span, supports);
            var routed = 绕行(span, fitted, world);
            if (routed.isEmpty()) return Optional.empty();
            int added = routed.get().size() - fitted.size();
            if (added == 0) return routed;
            terrain += added;
            if (terrain > 绕线路径.支点上限) return Optional.empty();
            supports = routed.get();
        }
    }

    private static Optional<List<节点>> 绕行(横向接触.跨段 span, List<节点> nodes, 碰撞场景 world) {
        if (nodes.isEmpty()) return Optional.of(nodes);
        var result = new ArrayList<节点>();
        var prev = span.a();
        for (int i = 0; i <= nodes.size(); i++) {
            var next = i == nodes.size() ? span.b() : nodes.get(i).位置;
            var detour = 绕线路径.求解(prev, next, List.of(), world);
            if (detour.isEmpty()) return Optional.empty();
            for (var pivot : detour.get()) result.add(节点.固定(pivot));
            if (i < nodes.size()) result.add(nodes.get(i));
            prev = next;
        }
        return Optional.of(result);
    }

    private static List<节点> 绷紧(横向接触.跨段 span, int index, List<横向接触> contacts, IntFunction<AABB> boxes) {
        var nodes = new ArrayList<节点>();
        var axis = span.b().subtract(span.a()).multiply(1, 0, 1);
        var unit = axis.normalize();
        var shapes = new LinkedHashMap<横向接触, 横向接触.轮廓>();
        for (var contact : contacts) {
            if (contact.线段() != index) continue;
            var box = boxes.apply(contact.实体());
            if (box == null) continue;
            span.截取(box, contact.反向()).ifPresent(shape -> shapes.put(contact, shape));
        }
        for (var entry : shapes.entrySet()) {
            var shape = entry.getValue();
            double radius = shape.半径();
            for (var other : shapes.values()) radius = Math.min(radius, shape.可用半径(other));
            shape = shape.限径(radius);
            for (var at : shape.采样())
                nodes.add(new 节点(at.subtract(span.a()).dot(unit), at, entry.getKey(), shape));
        }
        if (nodes.isEmpty()) return nodes;
        nodes.sort(Comparator.comparingDouble(节点::轴距).thenComparingInt(n -> n.来源.实体()));
        nodes.addFirst(节点.固定(span.a()));
        nodes.add(new 节点(axis.length(), span.b(), null, null));
        return 最短折线(nodes);
    }

    /** 从每个顶点向前扫，沿途受压面不断缩窄允许的斜率区间。只连接可见顶点，复杂度 O(n²)。 */
    private static List<节点> 最短折线(List<节点> nodes) {
        int n = nodes.size();
        double[] distance = new double[n];
        int[] parent = new int[n];
        java.util.Arrays.fill(distance, Double.POSITIVE_INFINITY);
        distance[0] = 0;
        var normal = nodes.get(1).法向();
        for (int i = 0; i < n - 1; i++) {
            var a = nodes.get(i);
            double low = Double.NEGATIVE_INFINITY, high = Double.POSITIVE_INFINITY;
            for (int j = i + 1; j < n; j++) {
                var b = nodes.get(j);
                double dx = b.轴距 - a.轴距;
                double dy = b.位置.subtract(a.位置).dot(normal);
                double slope = dy / Math.max(dx, 1e-9);
                if (slope >= low - 1e-9 && slope <= high + 1e-9) {
                    double cost = distance[i] + a.位置.distanceTo(b.位置);
                    if (cost < distance[j] - 1e-9) {
                        distance[j] = cost;
                        parent[j] = i;
                    }
                }
                if (b.法向().dot(normal) > 0) low = Math.max(low, slope);
                else high = Math.min(high, slope);
                if (low > high + 1e-9) break;
            }
        }
        var path = new ArrayList<节点>();
        for (int i = parent[n - 1]; i != 0; i = parent[i]) path.add(nodes.get(i));
        return path.reversed();
    }
}
