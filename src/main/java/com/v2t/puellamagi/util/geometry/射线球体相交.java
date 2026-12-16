// 文件路径: src/main/java/com/v2t/puellamagi/util/geometry/射线球体相交.java

package com.v2t.puellamagi.util.geometry;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 射线与球体相交的数学计算工具。
 *
 * <p><b>用途</b>：连续碰撞检测（CCD）——判定一条线段（投射物轨迹）是否穿过球体（护盾）。
 *
 * <p><b>算法原理</b>：将线段 $\overline{P_0P_1}$ 参数化为 $P(t) = P_0 + t(P_1 - P_0)$，
 * 代入球方程 $|P(t) - C|^2 = R^2$ 得到关于 $t$ 的二次方程，求解交点参数 $t \in [0, 1]$。
 *
 * <h3>为什么用连续检测而非离散检测</h3>
 * 离散检测只看"当前帧投射物是否在球内"，会漏掉高速穿透：
 * <pre>
 * 帧 N:   ●────→         球
 *               (○)
 * 帧 N+1:          ●──→   (投射物已穿过)
 * </pre>
 * 连续检测检查整条轨迹线段，无论速度多快都能捕获交点。
 *
 * <p>参考 Infinity 的 {@code RaySphereChecker.java}，但简化为单纯的数学工具。
 */
public final class 射线球体相交 {

    private 射线球体相交() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 相交结果。
     *
     * @param 相交       是否相交
     * @param 参数t      交点参数（$t \in [0, 1]$，表示交点在线段上的位置）
     * @param 交点       交点世界坐标
     * @param 球面法向   交点处球面的法向量（指向球外，单位向量）
     */
    public record 相交结果(boolean 相交, double 参数t, Vec3 交点, Vec3 球面法向) {
        /** 未相交的哨兵值。 */
        public static final 相交结果 未相交 = new 相交结果(false, -1.0, Vec3.ZERO, Vec3.ZERO);
    }

    /**
     * 检测线段 $\overline{起点 \to 终点}$ 是否与球体相交。
     *
     * <p><b>返回值语义</b>：
     * <ul>
     *   <li>若不相交：返回 {@link 相交结果#未相交}。</li>
     *   <li>若相交：返回<b>最近的交点</b>（线段起点最先碰到球面的点）。</li>
     * </ul>
     *
     * <p><b>数学推导</b>：设 $\vec{d} = 终点 - 起点$，$\vec{f} = 起点 - 球心$，代入
     * $|起点 + t\vec{d} - 球心|^2 = R^2$ 展开得：
     * $$a = \vec{d} \cdot \vec{d}$$
     * $$b = 2(\vec{f} \cdot \vec{d})$$
     * $$c = \vec{f} \cdot \vec{f} - R^2$$
     * $$\Delta = b^2 - 4ac$$
     * 若 $\Delta \geq 0$，则 $t = \frac{-b - \sqrt{\Delta}}{2a}$（取较小根，即最近交点）。
     *
     * @param 起点   线段起点（投射物上一帧位置）
     * @param 终点   线段终点（投射物当前帧位置）
     * @param 球心   球心坐标
     * @param 半径   球半径
     * @return 相交结果；若不相交返回 {@link 相交结果#未相交}
     */
    public static 相交结果 检测线段与球相交(Vec3 起点, Vec3 终点, Vec3 球心, double 半径) {
        Vec3 方向 = 终点.subtract(起点);
        double 线段长度平方 = 方向.lengthSqr();

        // 起点与终点重合（零长度线段），退化为点-球检测
        if (线段长度平方 < 1.0e-9) {
            double 距离 = 起点.distanceTo(球心);
            if (距离 <= 半径) {
                Vec3 法向 = 起点.subtract(球心).normalize();
                return new 相交结果(true, 0.0, 起点, 法向);
            }
            return 相交结果.未相交;
        }

        Vec3 起点到球心 = 起点.subtract(球心);

        // 二次方程系数
        double a = 线段长度平方;
        double b = 2.0 * 起点到球心.dot(方向);
        double c = 起点到球心.lengthSqr() - 半径 * 半径;

        double 判别式 = b * b - 4.0 * a * c;

        // 无交点
        if (判别式 < 0) {
            return 相交结果.未相交;
        }

        // 计算最近交点（取较小根）
        double 判别式开方 = Math.sqrt(判别式);
        double t = (-b - 判别式开方) / (2.0 * a);

        // 交点不在线段上（在延长线上）
        if (t < 0.0 || t > 1.0) {
            // 尝试较远交点（线段可能从球内部穿出）
            double t2 = (-b + 判别式开方) / (2.0 * a);
            if (t2 < 0.0 || t2 > 1.0) {
                return 相交结果.未相交;
            }
            t = t2;
        }

        Vec3 交点 = 起点.add(方向.scale(t));
        Vec3 法向 = 交点.subtract(球心).normalize();

        return new 相交结果(true, t, 交点, 法向);
    }

    /**
     * 简化版：只判断是否相交，不计算交点细节。
     *
     * <p>性能优化版本——当只需要是/否结果时，避免计算交点坐标。
     */
    public static boolean 是否相交(Vec3 起点, Vec3 终点, Vec3 球心, double 半径) {
        Vec3 方向 = 终点.subtract(起点);
        double 线段长度平方 = 方向.lengthSqr();

        if (线段长度平方 < 1.0e-9) {
            return 起点.distanceTo(球心) <= 半径;
        }

        Vec3 起点到球心 = 起点.subtract(球心);
        double a = 线段长度平方;
        double b = 2.0 * 起点到球心.dot(方向);
        double c = 起点到球心.lengthSqr() - 半径 * 半径;

        double 判别式 = b * b - 4.0 * a * c;
        if (判别式 < 0) {
            return false;
        }

        double 判别式开方 = Math.sqrt(判别式);
        double t1 = (-b - 判别式开方) / (2.0 * a);
        if (t1 >= 0.0 && t1 <= 1.0) {
            return true;
        }

        double t2 = (-b + 判别式开方) / (2.0 * a);
        return t2 >= 0.0 && t2 <= 1.0;
    }

    /**
     * 计算点到球心的方向（归一化向量）。
     *
     * <p>用于求球面法向量：给定球面上一点，其法向即"该点指向球外的方向" = (点 - 球心).normalize()。
     *
     * @param 点     球面上（或附近）的点
     * @param 球心   球心坐标
     * @return 单位向量；若点与球心重合返回 (0, 1, 0) 作为退化处理
     */
    public static Vec3 求球面法向(Vec3 点, Vec3 球心) {
        Vec3 偏移 = 点.subtract(球心);
        double 长度平方 = 偏移.lengthSqr();
        if (长度平方 < 1.0e-12) {
            // 点与球心几乎重合，无明确方向，返回向上作为默认
            return new Vec3(0, 1, 0);
        }
        return 偏移.scale(1.0 / Math.sqrt(长度平方));
    }
}
