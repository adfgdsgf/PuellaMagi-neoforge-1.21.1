package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 同一时间轴上的移动球。相对位移检测可以捕捉单刻内交错而过的高速目标。 */
public final class 相对扫掠 {
    private 相对扫掠() {}

    public record 行段<T>(T 来源, Vec3 起点, Vec3 速度, double 半径, double 时长) {
        public AABB 范围() { return new AABB(起点, 起点.add(速度.scale(时长))).inflate(半径 + 1e-8); }

        public double 相遇时刻(行段<T> 另) {
            var 差 = 另.起点.subtract(起点);
            var 相对 = 速度.subtract(另.速度);
            if (差.dot(相对) <= 1e-9 * 差.length()) return Double.POSITIVE_INFINITY;
            double 和 = 半径 + 另.半径;
            if (差.lengthSqr() <= 和 * 和) return 0;
            double 时间 = Math.min(时长, 另.时长);
            var 命中 = 射线球体相交.检测线段与球相交(Vec3.ZERO, 相对.scale(时间), 差, 和);
            if (!命中.相交() || 相对.dot(命中.球面法向()) >= -1e-9) return Double.POSITIVE_INFINITY;
            return 命中.参数t() * 时间;
        }
    }

    public record 相遇<T>(T 甲, T 乙, double 时刻) {}
    private record 候选<T>(行段<T> 段, AABB 盒) {}

    /** 横轴排序裁掉不相交的区间，仅保留最早一批接触。 */
    public static <T> List<相遇<T>> 最早(List<行段<T>> 各段) {
        if (各段.size() < 2) return List.of();
        var 组 = new ArrayList<候选<T>>(各段.size());
        for (var 段 : 各段) 组.add(new 候选<>(段, 段.范围()));
        组.sort(Comparator.comparingDouble(项 -> 项.盒.minX));
        double 最早 = Double.POSITIVE_INFINITY;
        var 结果 = new ArrayList<相遇<T>>();
        for (int i = 0; i < 组.size(); i++) {
            var 甲 = 组.get(i);
            for (int j = i + 1; j < 组.size(); j++) {
                var 乙 = 组.get(j);
                if (乙.盒.minX > 甲.盒.maxX) break;
                if (!甲.盒.intersects(乙.盒)) continue;
                double 时刻 = 甲.段.相遇时刻(乙.段);
                if (!Double.isFinite(时刻) || 时刻 > 最早) continue;
                if (时刻 < 最早) 结果.clear();
                最早 = 时刻;
                结果.add(new 相遇<>(甲.段.来源, 乙.段.来源, 时刻));
            }
        }
        return 结果;
    }
}
