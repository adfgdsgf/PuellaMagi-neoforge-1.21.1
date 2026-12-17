package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 一次求解的输入。沿旧线选取来向，已有接触跨过原始轴线时仍保持原侧。只存几何与编号。 */
public final class 接触跟踪 {
    private record 候选(横向接触 关系, double 间距, double 前缘, double 时刻) {}
    private static final Comparator<候选> 顺序 = Comparator.comparingDouble(候选::间距)
            .thenComparingInt(c -> c.关系.实体()).thenComparingInt(c -> c.关系.线段());

    private final Map<Integer, 横向接触> 已有 = new HashMap<>();
    private final Map<Integer, 候选> 最近 = new HashMap<>();
    private final List<线形> 旧形;
    private final double 扫掠距离;

    public 接触跟踪(受载路径 last, double reach) {
        扫掠距离 = reach;
        旧形 = last == null ? List.of() : last.跨段();
        if (last != null)
            for (var load : last.受力()) 已有.put(load.接触().实体(), load.接触());
    }

    public final class 跨 {
        private final int 编号;
        private final 横向接触.跨段 基线;
        private final 线形 上刻;
        private final Vec3 起移, 止移;

        private 跨(int index, 横向接触.跨段 span) {
            编号 = index;
            基线 = span;
            上刻 = index < 旧形.size() ? 旧形.get(index) : new 线形(List.of(span.a(), span.b()));
            起移 = span.a().subtract(上刻.点().getFirst());
            止移 = span.b().subtract(上刻.点().getLast());
        }

        public AABB 搜索范围() { return 上刻.搜索范围(扫掠距离).minmax(new AABB(基线.a(),基线.b())); }

        public boolean 连续() {
            double limit = 扫掠距离 * 扫掠距离;
            return 起移.lengthSqr() <= limit && 止移.lengthSqr() <= limit;
        }

        public void 采集(int id, AABB box, Vec3 movement) {
            if (movement.lengthSqr() <= 扫掠距离 * 扫掠距离) 采集行程(id,box,movement);
        }

        /** 已由移动求解确认的行程，不再根据两帧间的距离猜测是否发生传送。 */
        public void 采集行程(int id, AABB box, Vec3 movement) {
            if (!连续()) return;
            var prior = 已有.get(id);
            boolean retained = prior != null && prior.线段() == 编号;
            var side = 上刻.方位(box.move(movement.reverse()));
            boolean reverse = retained ? prior.反向() : side.反向();
            var shape = 基线.截取(box, reverse).orElse(null);
            if (shape == null) return;
            var sweep = 起移.lerp(止移,shape.轴距()/shape.跨长());
            if (!retained && side.间距() < 0) {
                var now = 上刻.方位(box.move(sweep.reverse()));
                if (now.反向() == reverse && now.间距() >= side.间距()) return;
            }
            double gap = retained ? Double.NEGATIVE_INFINITY : Math.max(0, side.间距() - movement.subtract(sweep).horizontalDistance());
            // 以旧形到物体边界的间距和相对法向位移估计本刻首次受压时间。
            double closing = movement.subtract(sweep).dot(shape.方向());
            double arrival = retained || side.间距() <= 0 || closing <= 0 ? 0 : Math.min(1,side.间距()/closing);
            var hit = new 候选(new 横向接触(编号, id, reverse), gap, shape.偏移() + shape.半径(),arrival);
            最近.merge(id, hit, (a, b) -> 顺序.compare(a,b) <= 0 ? a : b);
        }
    }

    public double 首触(List<横向接触> active) {
        return active.stream().mapToDouble(hit -> 最近.get(hit.实体()).时刻()).min().orElse(0);
    }

    public 跨 跨段(int index, 横向接触.跨段 span) { return new 跨(index, span); }

    /** 线只可能扫到两侧最远的受压面之间。保留偏移途中可能被线碰到的静止物体。 */
    public List<横向接触> 选取(int limit) {
        if (最近.isEmpty()) return List.of();
        var reach = new HashMap<Integer, double[]>();
        for (var c : 最近.values()) {
            var bounds = reach.computeIfAbsent(c.关系.线段(), key -> new double[2]);
            int side = c.关系.反向() ? 1 : 0;
            bounds[side] = Math.max(bounds[side], c.前缘);
        }
        return 最近.values().stream()
                .filter(c -> c.前缘 + reach.get(c.关系.线段())[c.关系.反向() ? 0 : 1] > 0)
                .sorted(顺序).limit(limit).map(候选::关系).toList();
    }
}
