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
