package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 同一时间轴上的移动球。相对位移检测可以捕捉单刻内交错而过的高速目标。 */
public final class 相对扫掠 {
    private 相对扫掠() {}

    public record 行段<T>(T 来源, Vec3 起点, Vec3 速度, double 半径, double 时长,球组 轮廓) {
        public 行段(T 来源,Vec3 起点,Vec3 速度,double 半径,double 时长) {
            this(来源,起点,速度,半径,时长,null);
        }
        public AABB 范围() {
            var 盒=轮廓==null ? new AABB(起点,起点).inflate(半径) : 轮廓.范围(起点);
            return 盒.expandTowards(速度.scale(时长)).inflate(1e-8);
        }

        private 行段<T> 局部(球组.球 球) {
            return new 行段<>(来源,起点.add(球.偏移()),速度,球.半径(),时长);
        }

        /** 先排除整个物体，只有范围相交才访问其截面。同一对物体只取最早的一处。 */
        private 相遇<T> 首碰(行段<T> 另) {
            if (轮廓==null && 另.轮廓==null) {
                double t=单球时刻(另);
                return Double.isFinite(t)?new 相遇<>(来源,另.来源,t,Vec3.ZERO,半径+另.半径):null;
            }
            var 甲球=轮廓==null?球组.单球(半径):轮廓;
            var 乙球=另.轮廓==null?球组.单球(另.半径):另.轮廓;
            相遇<T> 首=null;
            var 总盒=另.范围();
            for(var a:甲球.各球()) {
                var 左=局部(a);
                if(!左.范围().intersects(总盒)) continue;
                for(var b:乙球.各球()) {
                    var 右=另.局部(b);
                    double t=左.单球时刻(右);
                    if(Double.isFinite(t) && (首==null || t<首.时刻))
                        首=new 相遇<>(来源,另.来源,t,b.偏移().subtract(a.偏移()),a.半径()+b.半径());
                }
            }
            return 首;
        }

        public double 相遇时刻(行段<T> 另) {
            var 交=首碰(另);
            return 交==null?Double.POSITIVE_INFINITY:交.时刻();
        }

        private double 单球时刻(行段<T> 另) {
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

    public record 相遇<T>(T 甲, T 乙, double 时刻, Vec3 局部差, double 接触距离) {}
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
                var 碰=甲.段.首碰(乙.段);
                if (碰==null || 碰.时刻()>最早) continue;
                double 时刻=碰.时刻();
                if (时刻 < 最早) 结果.clear();
                最早 = 时刻;
                结果.add(碰);
            }
        }
        return 结果;
    }
}
