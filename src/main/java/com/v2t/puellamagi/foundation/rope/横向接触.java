package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 只记录跨段、物体与来向。圆截面大小取自该物体的水平碰撞箱，切点由入射与出射线段共同决定。 */
public record 横向接触(int 线段, int 实体, boolean 反向) {
    public static double 半径(AABB box) { return Math.min(box.getXsize(), box.getZsize()) * .5; }

    public record 跨段(Vec3 a, Vec3 b) {
        public static 跨段 取(Vec3 start, Vec3 end, List<Vec3> pivots, int i) {
            return new 跨段(i == 0 ? start : pivots.get(i - 1), i == pivots.size() ? end : pivots.get(i));
        }

        public Optional<轮廓> 截取(AABB box, boolean reverse) {
            var axis = b.subtract(a).multiply(1, 0, 1);
            double span = axis.length();
            if (span < 1e-4) return Optional.empty();
            var along = axis.scale(1 / span);
            double center = box.getCenter().subtract(a).dot(along);
            if (center <= 0 || center >= span) return Optional.empty();
            var origin = a.lerp(b, center / span);
            if (origin.y < box.minY || origin.y > box.maxY) return Optional.empty();
            var normal = new Vec3(-along.z, 0, along.x);
            if (reverse) normal = normal.reverse();
            return Optional.of(new 轮廓(origin, b.subtract(a).scale(1 / span), normal,
                    box.getCenter().subtract(origin).dot(normal), 半径(box), center, span));
        }
    }

    public record 轮廓(Vec3 基点, Vec3 切向, Vec3 方向, double 偏移, double 半径, double 轴距, double 跨长) {
        // 弦与接触面的最大偏差控制在 1/8 个方块纹素内，体型越大取样越密。
        private static final double 最大弦高 = 1.0 / (16 * 8);

        /**
         * 两侧接触面都包含朝身体一侧延伸的约束。MC 允许碰撞箱互相穿入，
         * 对向约束交叠时按半径比例平分可用间隙，避免相邻采样点反复穿插。
         */
        double 可用半径(轮廓 other) {
            if (方向.dot(other.方向) >= 0) return 半径;
            double clearance = Math.hypot(轴距 - other.轴距, Math.max(0, -偏移 - other.偏移));
            double diameter = 半径 + other.半径;
            return clearance >= diameter ? 半径 : 半径 * clearance / diameter;
        }

        轮廓 限径(double radius) {
            return radius == 半径 ? this : new 轮廓(基点, 切向, 方向, 偏移, radius, 轴距, 跨长);
        }

        Vec3 圆心() { return 基点.add(方向.scale(偏移)); }

        private Vec3 弧点(double angle) {
            return 圆心().add(切向.scale(半径 * Math.sin(angle))).add(方向.scale(半径 * Math.cos(angle)));
        }

        /** 相邻两个截面的公切线。另一侧的半径带负号，固定支点半径为零。 */
        double 切角(Vec3 neighbor, double signedRadius, boolean incoming) {
            var delta = neighbor.subtract(圆心());
            double along = delta.x * 切向.x + delta.z * 切向.z;
            double outward = delta.dot(方向);
            double distance = Math.hypot(along, outward);
            double shift = Math.asin(Math.clamp((半径 - signedRadius) / Math.max(1e-9, distance), -1, 1));
            double angle = Math.atan2(-outward, Math.abs(along)) + shift;
            return Math.clamp(incoming ? -angle : angle, -Math.PI / 2, Math.PI / 2);
        }

        /** 只细分实际接触的圆弧，直段从切点出发。限制相邻弦夹角，浅压时也有完整的入切点和出切点。 */
        List<Vec3> 接触面(double from, double to) {
            if (半径 < 1e-9) return List.of(圆心());
            var points = new ArrayList<Vec3>();
            points.add(弧点(from));
            if (from < 0 && to > 0) {
                追加圆弧(points, from, 0);
                追加圆弧(points, 0, to);
            } else 追加圆弧(points, from, to);
            return points;
        }

        private void 追加圆弧(List<Vec3> points, double from, double to) {
            int steps = Math.max(1, (int) Math.ceil((to - from) / Math.toRadians(4)));
            for (int i = 1; i <= steps; i++) points.add(弧点(from + (to - from) * i / steps));
        }

        /** 粗采样只用于筛选承载物和绕行次序。 */
        List<Vec3> 采样() {
            double radius = 半径;
            if (radius < 1e-9) return List.of(圆心());
            int n = Math.max(1, (int) Math.ceil(Math.PI / (4 * Math.acos(1 - 最大弦高 / Math.max(最大弦高, radius)))));
            var points = new ArrayList<Vec3>(2 * n + 1);
            for (int i = -n; i <= n; i++) {
                double angle = Math.PI * i / (2 * n);
                double offset = radius * Math.sin(angle);
                if (轴距 + offset <= 0 || 轴距 + offset >= 跨长) continue;
                points.add(弧点(angle));
            }
            return points;
        }
    }

    public Optional<轮廓> 解析(Vec3 a, Vec3 b, List<Vec3> bends, AABB box) {
        if (线段 < 0 || 线段 > bends.size()) return Optional.empty();
        return 跨段.取(a, b, bends, 线段).截取(box, 反向);
    }
}
