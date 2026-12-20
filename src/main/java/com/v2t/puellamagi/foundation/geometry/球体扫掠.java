package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/** 一次位移的球心路径。时间参数在 [0, 1] 内，未接触返回正无穷。 */
public record 球体扫掠(Vec3 起点, Vec3 终点, double 半径) {
    public 球体扫掠 {
        if (!(半径 > 0) || !Double.isFinite(半径)) throw new IllegalArgumentException("扫掠半径必须为有限正数");
    }

    public AABB 范围() { return new AABB(起点, 终点).inflate(半径 + 1e-8); }
    public Vec3 球心(double 时刻) { return 起点.lerp(终点, 时刻); }

    /** 球体最先接触目标时的球心。仅此之前的物体可以挡住这次运动。 */
    public Vec3 止于(AABB 目标) {
        return 球心(Math.min(1, 首次接触(目标)));
    }

    /** 合并不同来源的碰撞盒。等时保留先提交的表面，目标可以是方块或实体。 */
    public final class 最近接触<T> {
        private double 时刻 = Double.POSITIVE_INFINITY;
        private T 目标;
        private AABB 表面;

        public void 检查(AABB 盒, T 对象) {
            double t = 首次接触(盒);
            if (t >= 时刻) return;
            时刻 = t;
            表面 = 盒;
            目标 = 对象;
        }

        public boolean 命中() { return 表面 != null; }
        public double 时刻() { return 时刻; }
        public T 目标() { return 目标; }
        public double 重叠深度() { return Math.max(0,半径-Math.sqrt(表面.distanceToSqr(位置()))); }
        public Vec3 位置() { return 球心(时刻); }

        /** 离球心最近的点给出面、棱、角上各自的法线。 */
        public Vec3 外法向() {
            Vec3 方向 = 离盒向量(位置(),表面);
            double 长度 = 方向.length();
            return 长度 == 0 ? 起点.subtract(终点).normalize() : 方向.scale(1 / 长度);
        }
    }

    public <T> 最近接触<T> 扫过(碰撞场景 场景) {
        var 最近 = new 最近接触<T>();
        场景.收集(范围(), 盒 -> 最近.检查(盒, null));
        return 最近;
    }

    /** 球心穿过盒面所在的平面时，最近点可能从面切换到棱或角。每个区间内距离平方都是二次式。 */
    public double 首次接触(AABB 盒) {
        double 半径平方 = 半径 * 半径;
        double 初距 = 盒.distanceToSqr(起点);
        if (初距 < 半径平方) return 0;
        var 位移 = 终点.subtract(起点);
        if (初距 == 半径平方) {
            double 趋势 = 偏离(起点.x, 盒.minX, 盒.maxX) * 位移.x
                    + 偏离(起点.y, 盒.minY, 盒.maxY) * 位移.y
                    + 偏离(起点.z, 盒.minZ, 盒.maxZ) * 位移.z;
            return 趋势 < 0 ? 0 : Double.POSITIVE_INFINITY;
        }
        if (!范围().intersects(盒)) return Double.POSITIVE_INFINITY;

        double[] 边界 = new double[8];
        int 数量 = 1;
        数量 = 分段(边界, 数量, 起点.x, 位移.x, 盒.minX, 盒.maxX);
        数量 = 分段(边界, 数量, 起点.y, 位移.y, 盒.minY, 盒.maxY);
        数量 = 分段(边界, 数量, 起点.z, 位移.z, 盒.minZ, 盒.maxZ);
        边界[数量++] = 1;
        Arrays.sort(边界, 0, 数量);
        for (int i = 1; i < 数量; i++) {
            double 左 = 边界[i - 1], 右 = 边界[i];
            if (左 == 右) continue;
            var 中 = 球心((左 + 右) * .5);
            double vx = 中.x < 盒.minX || 中.x > 盒.maxX ? 位移.x : 0;
            double vy = 中.y < 盒.minY || 中.y > 盒.maxY ? 位移.y : 0;
            double vz = 中.z < 盒.minZ || 中.z > 盒.maxZ ? 位移.z : 0;
            var 首 = 球心(左);
            double x = 偏离(首.x, 盒.minX, 盒.maxX);
            double y = 偏离(首.y, 盒.minY, 盒.maxY);
            double z = 偏离(首.z, 盒.minZ, 盒.maxZ);
            double c = x*x + y*y + z*z - 半径平方;
            if (c <= 0) return 左;
            double b = -(x*vx + y*vy + z*vz);
            if (b <= 0) continue;
            double a = vx*vx + vy*vy + vz*vz;
            double 判别式 = b*b - a*c;
            if (判别式 < -Math.ulp(b*b) * 4) continue;
            double 时间 = c / (b + Math.sqrt(Math.max(0, 判别式)));
            if (时间 <= 右 - 左) return 左 + 时间;
        }
        return 盒.distanceToSqr(终点) <= 半径平方 ? 1 : Double.POSITIVE_INFINITY;
    }

    /** 从盒上最近点指向球心。球心落在盒内时没有唯一的外法向。 */
    public static Vec3 离盒向量(Vec3 点,AABB 盒) {
        return new Vec3(偏离(点.x,盒.minX,盒.maxX),偏离(点.y,盒.minY,盒.maxY),偏离(点.z,盒.minZ,盒.maxZ));
    }

    private static double 偏离(double 值, double 下限, double 上限) {
        return 值 - Math.clamp(值, 下限, 上限);
    }

    private static int 分段(double[] 边界, int 数量, double 起点, double 速度, double 小, double 大) {
        if (速度 == 0) return 数量;
        double a = (小 - 起点) / 速度, b = (大 - 起点) / 速度;
        if (a > 0 && a < 1) 边界[数量++] = a;
        if (b > 0 && b < 1) 边界[数量++] = b;
        return 数量;
    }
}
