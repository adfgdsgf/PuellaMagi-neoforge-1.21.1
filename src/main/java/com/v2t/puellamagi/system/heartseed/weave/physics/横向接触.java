package com.v2t.puellamagi.system.heartseed.weave.physics;

import com.v2t.puellamagi.system.physics.接触面;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 一段受两侧支撑的线被实体压弯。只同步接触关系，客户端用插值后的碰撞箱重建两个切点。 */
public record 横向接触(int 线段, int 实体, boolean 反向) {
    public record 形变(Vec3 方向, Vec3 左, Vec3 右, double 伸长率) {
        public List<Vec3> 插入(List<Vec3> pivots, int index) {
            var result = new ArrayList<>(pivots);
            result.add(index, 左);
            result.add(index + 1, 右);
            return result;
        }

        public 张力.侧压 侧压(Vec3 velocity, double inverseMass) {
            return new 张力.侧压(方向, 伸长率, velocity, inverseMass);
        }
    }

    public record 跨段(Vec3 a, Vec3 b) {
        public static 跨段 取(Vec3 start, Vec3 end, List<Vec3> pivots, int i) {
            return new 跨段(i == 0 ? start : pivots.get(i - 1), i == pivots.size() ? end : pivots.get(i));
        }

        private Vec3 水平() { return b.subtract(a).multiply(1, 0, 1); }

        private Vec3 正向() {
            var axis = 水平();
            return new Vec3(-axis.z, 0, axis.x);
        }

        public boolean 反向(Vec3 movement) { return movement.dot(正向()) < 0; }

        /** 先求沿平面法向的进入时刻，再校验当时是否位于有限线段和实体高度内。 */
        public double 进入时刻(AABB box, Vec3 delta) {
            var normal = 正向();
            if (normal.lengthSqr() < 1e-8) return Double.POSITIVE_INFINITY;
            var plane = new 接触面(a, 反向(delta) ? normal.reverse() : normal);
            double t = plane.进入时刻(box, delta);
            if (!Double.isFinite(t)) return t;
            var at = box.move(delta.scale(t - 1)).inflate(1e-6);
            return at.contains(a) || at.clip(a, b).isPresent() ? t : Double.POSITIVE_INFINITY;
        }

        public Optional<形变> 弯曲(AABB box, boolean reverse) {
            var axis = 水平();
            double span = axis.length();
            if (span < 1e-4) return Optional.empty();
            var along = axis.scale(1 / span);
            var plane = new 接触面(a, reverse ? 正向().reverse() : 正向());
            double depth = plane.压入(box);
            if (depth <= 0) return Optional.empty();
            double center = box.getCenter().subtract(a).dot(along);
            double radius = 接触面.投影半径(box, along);
            if (center <= 0 || center >= span) return Optional.empty();
            double y = a.y + (b.y - a.y) * (center / span);
            if (y < box.minY || y > box.maxY) return Optional.empty();
            var n = plane.法向();
            var offset = n.scale(depth);
            var left = a.lerp(b, Math.max(0, (center - radius) / span)).add(offset);
            var right = a.lerp(b, Math.min(1, (center + radius) / span)).add(offset);
            // 对压入深度求线长的导数，等于左右两段单位向量沿法向的投影之和。
            double factor = left.subtract(a).normalize().dot(n) + right.subtract(b).normalize().dot(n);
            return Optional.of(new 形变(n, left, right, factor));
        }
    }

    public Optional<形变> 解析(Vec3 a, Vec3 b, List<Vec3> bends, AABB box) {
        if (线段 < 0 || 线段 > bends.size()) return Optional.empty();
        return 跨段.取(a, b, bends, 线段).弯曲(box, 反向);
    }
}
