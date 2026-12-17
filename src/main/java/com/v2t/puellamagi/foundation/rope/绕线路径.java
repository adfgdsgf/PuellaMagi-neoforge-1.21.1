package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 从上次的折线继续求解。只在有遮挡的线段上增设支点，能直达时立即解绕。 */
public final class 绕线路径 {
    public static final int 支点上限 = 10;
    private static final double 间隙 = .035;

    public interface 障碍 {
        Optional<AABB> 首个(Vec3 a, Vec3 b);
        boolean 空闲(Vec3 point);

        /** 将局部碰撞箱并入已有场景，取这一段最先到达的表面。 */
        default 障碍 包含(AABB bounds) {
            var scene = this;
            return new 障碍() {
                @Override public boolean 空闲(Vec3 p) { return !bounds.contains(p) && scene.空闲(p); }
                @Override public Optional<AABB> 首个(Vec3 from,Vec3 to) {
                    var hit = bounds.clip(from,to).orElse(null);
                    if (hit == null) return scene.首个(from,to);
                    return scene.首个(from,hit).or(() -> Optional.of(bounds));
                }
            };
        }
    }

    private 绕线路径() {}

    public static Optional<List<Vec3>> 求解(Vec3 start, Vec3 end, List<Vec3> old, 障碍 world) {
        if (world.首个(start, end).isEmpty()) return Optional.of(List.of());
        var nodes = new ArrayList<Vec3>();
        nodes.add(start);
        for (var point : old) if (world.空闲(point)) nodes.add(point);
        nodes.add(end);
        for (int i = 0; i + 2 < nodes.size();) {
            if (world.首个(nodes.get(i), nodes.get(i + 2)).isEmpty()) nodes.remove(i + 1);
            else i++;
        }
        for (int i = 0; i + 1 < nodes.size();) {
            var a = nodes.get(i);
            var b = nodes.get(i + 1);
            var hit = world.首个(a, b);
            if (hit.isEmpty()) { i++; continue; }
            if (nodes.size() >= 支点上限 + 2) return Optional.empty();
            var detour = 绕过(a, b, hit.get(), world);
            if (detour.isEmpty() || nodes.size() + detour.size() > 支点上限 + 2) return Optional.empty();
            nodes.addAll(i + 1, detour);
        }
        return Optional.of(List.copyOf(nodes.subList(1, nodes.size() - 1)));
    }

    /** 棱间的面被邻块遮住时，沿实际命中的相邻碰撞箱向外找边。开销只发生在新增绕点时。 */
    private static List<Vec3> 绕过(Vec3 a, Vec3 b, AABB box, 障碍 world) {
        var blocked = new ArrayList<AABB>();
        for (int depth = 0; depth < 支点上限; depth++) {
            if (box.contains(a) || box.contains(b)) break;
            blocked.clear();
            var path = 切点(a,b,box,world,blocked);
            if (!path.isEmpty()) return path;
            var outer = box;
            for (var other : blocked) {
                if (!box.inflate(间隙).intersects(other)) continue;
                var expanded = outer.minmax(other);
                if (!expanded.contains(a) && !expanded.contains(b)) outer = expanded;
            }
            if (outer.equals(box)) break;
            box = outer;
        }
        return List.of();
    }

    /** 在碰撞盒的十二条棱上找一到两个切点，第三坐标按两端到棱的距离插值。 */
    private static List<Vec3> 切点(Vec3 a, Vec3 b, AABB box, 障碍 world, List<AABB> blocked) {
        var bounds = box.inflate(间隙);
        var from = new ArrayList<Vec3>();
        var to = new ArrayList<Vec3>();
        var starts = new double[]{a.x, a.y, a.z};
        var ends = new double[]{b.x, b.y, b.z};
        var low = new double[]{bounds.minX, bounds.minY, bounds.minZ};
        var high = new double[]{bounds.maxX, bounds.maxY, bounds.maxZ};
        double[] point = new double[3];
        for (int k = 0; k < 3; k++) {
            int x = (k + 1) % 3, y = (k + 2) % 3;
            for (int edge = 0; edge < 4; edge++) {
                point[x] = (edge & 1) == 0 ? low[x] : high[x];
                point[y] = (edge & 2) == 0 ? low[y] : high[y];
                double da = Math.hypot(starts[x] - point[x], starts[y] - point[y]);
                double db = Math.hypot(ends[x] - point[x], ends[y] - point[y]);
                point[k] = Math.clamp(starts[k] + (ends[k] - starts[k]) * da / Math.max(1e-8, da + db), low[k], high[k]);
                var p = new Vec3(point[0], point[1], point[2]);
                if (a.distanceToSqr(p) < 1e-8 || b.distanceToSqr(p) < 1e-8 || !world.空闲(p)) continue;
                if (box.clip(a, p).isEmpty()) from.add(p);
                if (box.clip(p, b).isEmpty()) to.add(p);
            }
        }
        List<Vec3> best = List.of();
        double shortest = Double.POSITIVE_INFINITY;
        for (var first : from) for (var last : to) {
            double distance = a.distanceTo(first) + first.distanceTo(last) + last.distanceTo(b);
            if (distance >= shortest || box.clip(first, last).isPresent()) continue;
            // 两个转角之间必须是外露面。上下相接的方块不能把中间的接缝当成通路。
            if (!first.equals(last)) {
                var obstacle = world.首个(first,last);
                if (obstacle.isPresent()) {
                    blocked.add(obstacle.get());
                    continue;
                }
            }
            shortest = distance;
            best = first.equals(last) ? List.of(first) : List.of(first, last);
        }
        return best;
    }

    public static double 长度(Vec3 a, Vec3 b, List<Vec3> pivots) {
        double length = 0;
        for (var pivot : pivots) {
            length += pivot.distanceTo(a);
            a = pivot;
        }
        return length + a.distanceTo(b);
    }
}
