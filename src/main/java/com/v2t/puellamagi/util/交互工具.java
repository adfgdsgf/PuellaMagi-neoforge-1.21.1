// 文件路径: src/main/java/com/v2t/puellamagi/util/交互工具.java

package com.v2t.puellamagi.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * 交互工具
 *
 * 封装玩家交互距离相关的计算
 * 自适应读取玩家属性，不硬编码数值
 */
public final class 交互工具 {

    private 交互工具() {}

    /**
     * 获取玩家的实体交互距离
     *
     * @param player 玩家
     * @return 交互距离（方块）
     */
    public static double 获取实体交互距离(Player player) {
        return player.entityInteractionRange();
    }

    /**
     * 获取玩家的方块交互距离
     *
     * @param player 玩家
     * @return 交互距离（方块）
     */
    public static double 获取方块交互距离(Player player) {
        return player.blockInteractionRange();
    }

    /**
     * 检查玩家是否在实体交互范围内
     *
     * @param player 玩家
     * @param target 目标实体
     * @return 是否在范围内
     */
    public static boolean 在实体交互范围内(Player player, Entity target) {
        if (target == null) return false;
        double 距离 = player.distanceTo(target);
        double 交互距离 = 获取实体交互距离(player);
        return 距离 <= 交互距离;
    }

    /**
     * 检查玩家是否在指定范围内（用于需要自定义范围的场景）
     *
     * @param player 玩家
     * @param target 目标实体
     * @param 额外距离 在基础交互距离上增加的额外距离
     * @return 是否在范围内
     */
    public static boolean 在扩展范围内(Player player, Entity target, double 额外距离) {
        if (target == null) return false;
        double 距离 = player.distanceTo(target);
        double 交互距离 = 获取实体交互距离(player) + 额外距离;
        return 距离 <= 交互距离;
    }

    // ==================== 准星射线 ====================

    /**
     * 获取玩家准星指向的生物（射线检测）
     *
     * 从玩家视点沿视线方向投射，命中第一个满足条件的生物。
     * 通用方法，供瞄准类技能复用（如灾厄标记、未来的指向型技能）。
     *
     * @param player   发起射线的玩家
     * @param 最大距离 射线最大长度（方块）
     * @param 过滤条件 命中候选过滤（如排除自己、排除队友）；传 null 表示不过滤
     * @return 命中的生物，未命中返回 null
     */
    @Nullable
    public static LivingEntity 获取准星指向生物(Player player, double 最大距离, @Nullable Predicate<LivingEntity> 过滤条件) {
        if (player == null) return null;

        Vec3 起点 = player.getEyePosition();
        Vec3 朝向 = player.getViewVector(1.0f);
        Vec3 终点 = 起点.add(朝向.scale(最大距离));

        // 在射线包围盒内收集候选实体（含多部位实体的部件）
        AABB 搜索框 = player.getBoundingBox().expandTowards(朝向.scale(最大距离)).inflate(1.0);

        LivingEntity 命中目标 = null;
        double 最近距离平方 = 最大距离 * 最大距离;

        for (Entity 候选 : player.level().getEntities(player, 搜索框, e -> true)) {
            LivingEntity 生物 = 解析为生物(候选);
            if (生物 == null) continue;
            if (生物 == player) continue;
            if (过滤条件 != null && !过滤条件.test(生物)) continue;

            // 用候选自身的碰撞盒做精确射线相交
            AABB 盒 = 候选.getBoundingBox().inflate(候选.getPickRadius());
            var 相交 = 盒.clip(起点, 终点);
            if (相交.isEmpty()) continue;

            double 距离平方 = 起点.distanceToSqr(相交.get());
            if (距离平方 < 最近距离平方) {
                最近距离平方 = 距离平方;
                命中目标 = 生物;
            }
        }

        return 命中目标;
    }

    /**
     * 把候选实体解析为生物：直接是生物则返回自身；
     * 是多部位实体的部件（如末影龙身体）则返回其父实体（若父为生物）。
     */
    @Nullable
    private static LivingEntity 解析为生物(Entity 候选) {
        if (候选 instanceof LivingEntity 生物) {
            return 生物;
        }
        if (候选 instanceof PartEntity<?> 部件 && 部件.getParent() instanceof LivingEntity 父生物) {
            return 父生物;
        }
        return null;
    }
}
