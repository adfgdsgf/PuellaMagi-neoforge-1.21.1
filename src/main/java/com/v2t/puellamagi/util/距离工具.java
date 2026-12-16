// 文件路径: src/main/java/com/v2t/puellamagi/util/距离工具.java

package com.v2t.puellamagi.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 相对距离工具
 *
 * 纯静态计算，无任何业务数值（"多远算近"、"强度曲线"等由调用方按配置决定）。
 * 设计为静态工具而非抽象基类：距离计算是无状态纯计算，
 * 不同用途的差异只在数值（走配置），不在算法，无需为每种用途造子类。
 *
 * 复用场景：灾厄强度计算、技能瞄准、范围效果判定等任何需要"两实体距离"的场景。
 *
 * 跨维度约定：不同维度视为"无限远"，距离返回 {@link Double#MAX_VALUE}，
 * 调用方据此判定"够不到"（如灾厄不发作）。
 */
public final class 距离工具 {

    private 距离工具() {}

    /**
     * 两实体是否处于同一维度
     */
    public static boolean 同维度(Entity a, Entity b) {
        if (a == null || b == null) return false;
        return a.level().dimension().equals(b.level().dimension());
    }

    /**
     * 两实体的直线距离（含高度差）
     *
     * @return 距离；跨维度返回 {@link Double#MAX_VALUE}
     */
    public static double 距离(Entity a, Entity b) {
        if (a == null || b == null) return Double.MAX_VALUE;
        if (!同维度(a, b)) return Double.MAX_VALUE;
        return Math.sqrt(a.distanceToSqr(b));
    }

    /**
     * 两实体的距离平方（避免开方，性能更优；比较距离时优先用此方法）
     *
     * @return 距离平方；跨维度返回 {@link Double#MAX_VALUE}
     */
    public static double 距离平方(Entity a, Entity b) {
        if (a == null || b == null) return Double.MAX_VALUE;
        if (!同维度(a, b)) return Double.MAX_VALUE;
        return a.distanceToSqr(b);
    }

    /**
     * 两实体的水平距离（忽略 Y 轴高度差）
     *
     * @return 水平距离；跨维度返回 {@link Double#MAX_VALUE}
     */
    public static double 水平距离(Entity a, Entity b) {
        if (a == null || b == null) return Double.MAX_VALUE;
        if (!同维度(a, b)) return Double.MAX_VALUE;
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * 实体 a 是否在以 b 为中心、指定半径的球形范围内
     *
     * @param 半径 范围半径（方块数）
     * @return 同维度且在范围内为 true；跨维度恒为 false
     */
    public static boolean 在半径内(Entity a, Entity b, double 半径) {
        if (a == null || b == null) return false;
        if (!同维度(a, b)) return false;
        return a.distanceToSqr(b) <= 半径 * 半径;
    }

    /**
     * 实体到指定坐标的距离（同维度由调用方保证）
     *
     * @return 距离
     */
    public static double 到坐标距离(Entity a, Vec3 坐标) {
        if (a == null || 坐标 == null) return Double.MAX_VALUE;
        return Math.sqrt(a.distanceToSqr(坐标.x, 坐标.y, 坐标.z));
    }
}
