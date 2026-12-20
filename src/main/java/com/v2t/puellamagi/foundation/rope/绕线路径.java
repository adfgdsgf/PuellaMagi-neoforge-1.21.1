package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.三角面;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 沿已有折线逐跨绕障。只有能连续拉直且不穿过碰撞体的转角才允许释放。 */
public final class 绕线路径 {
    public static final int 支点上限 = 10;
    /** 预留线身截面及其绕棱转向的空间，薄线保持原有的贴面净空。 */
    private static double 净空(double radius) { return Math.max(.035,radius*Math.sqrt(2)); }

    /** 与切点求解共用棱边偏移，供移动障碍区分随体接触与外部支点。 */
    public static boolean 棱上(AABB box,Vec3 point,double radius) {
        if(box==null) return false;
        var edge=box.inflate(净空(radius));
        if(!edge.inflate(1e-5).contains(point)) return false;
        int faces=0;
        if(Math.min(point.x-edge.minX,edge.maxX-point.x)<1e-5) faces++;
        if(Math.min(point.y-edge.minY,edge.maxY-point.y)<1e-5) faces++;
        if(Math.min(point.z-edge.minZ,edge.maxZ-point.z)<1e-5) faces++;
        return faces>=2;
    }

    private 绕线路径() {}

    public static Optional<List<Vec3>> 求解(Vec3 start, Vec3 end, List<Vec3> old, 碰撞场景 world) {
        return 求解(start,end,old,world,0);
    }

    public static Optional<List<Vec3>> 求解(Vec3 start,Vec3 end,List<Vec3> old,碰撞场景 world,double radius) {
        if (old.isEmpty() && world.首个(start, end).isEmpty()) return Optional.of(List.of());
        var nodes = new ArrayList<Vec3>();
        nodes.add(start);
        for (var point : old) if (world.空闲(point)) nodes.add(point);
        nodes.add(end);
        for (int i = 0; i + 1 < nodes.size();) {
            var a = nodes.get(i);
            var b = nodes.get(i + 1);
            var hit = world.首个(a, b);
            if (hit.isEmpty()) { i++; continue; }
            if (nodes.size() >= 支点上限 + 2) return Optional.empty();
            var detour = 绕过(a, b, hit.get(), world,净空(radius));
            if (detour.isEmpty() || nodes.size() + detour.size() > 支点上限 + 2) return Optional.empty();
            nodes.addAll(i + 1, detour);
        }
        // 两端隔着柱子绕行后，即使另一侧可以直达，线也不能穿过柱子换边。
        // 每次只缩掉一个局部转角。邻段发生改变时回退一步，一次解开连续松脱的多个支点。
        for (int i = 1; i + 1 < nodes.size();) {
            var a = nodes.get(i - 1);
            var b = nodes.get(i + 1);
            if (world.首个(a,b).isPresent() || world.遮挡(new 三角面(a,nodes.get(i),b))) {
                i++;
                continue;
            }
            nodes.remove(i);
            i = Math.max(1,i - 1);
        }
        return Optional.of(List.copyOf(nodes.subList(1, nodes.size() - 1)));
    }

    public static boolean 畅通(Vec3 start,Vec3 end,List<Vec3> pivots,碰撞场景 world) {
        var prev=start;
        for(var p:pivots) {
            if(world.首个(prev,p).isPresent()) return false;
            prev=p;
        }
        return world.首个(prev,end).isEmpty();
    }

    /** 插值后的线端可能还在障碍另一侧。只补被阻挡的跨段，保留其余已确认的支点和受力弧。 */
    public static Optional<List<Vec3>> 补齐(Vec3 start,Vec3 end,List<Vec3> pivots,碰撞场景 world) {
        return 补齐(start,end,pivots,world,0);
    }

    public static Optional<List<Vec3>> 补齐(Vec3 start,Vec3 end,List<Vec3> pivots,碰撞场景 world,double radius) {
        ArrayList<Vec3> result=null;
        for (int i=0;i<=pivots.size();i++) {
            var a=i==0 ? start : pivots.get(i-1);
            var b=i==pivots.size() ? end : pivots.get(i);
            if (world.首个(a,b).isPresent()) {
                var detour=求解(a,b,List.of(),world,radius);
                if (detour.isEmpty()) return Optional.empty();
                if (result==null) result=new ArrayList<>(pivots.subList(0,i));
                result.addAll(detour.get());
            }
            if (result!=null && i<pivots.size()) result.add(b);
        }
        return Optional.of(result==null ? pivots : result);
    }

    /** 棱间的面被邻块遮住时，沿实际命中的相邻碰撞箱向外找边。开销只发生在新增绕点时。 */
    private static List<Vec3> 绕过(Vec3 a, Vec3 b, AABB box, 碰撞场景 world,double 间隙) {
        var blocked = new ArrayList<AABB>();
        for (int depth = 0; depth < 支点上限; depth++) {
            if (box.contains(a) || box.contains(b)) break;
            blocked.clear();
            var path = 切点(a,b,box,world,blocked,间隙);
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
    private static List<Vec3> 切点(Vec3 a, Vec3 b, AABB box, 碰撞场景 world, List<AABB> blocked,double 间隙) {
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
