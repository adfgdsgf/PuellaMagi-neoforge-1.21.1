package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import org.jetbrains.annotations.Nullable;
import java.util.function.Predicate;
import java.util.Optional;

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

    public static final double 准星距离 = 32;

    /** 准星可见段只保存坐标和实体号，多个反馈与操作可以共享同一次拾取。 */
    public record 视线(Vec3 起点, Vec3 终点, int 生物, @Nullable BlockPos 方块) {
        public 视线 限制(double range) {
            if (起点.distanceToSqr(终点) <= range * range) return this;
            return new 视线(起点,起点.add(终点.subtract(起点).normalize().scale(range)),0,null);
        }
    }

    public static 视线 准星(Entity view, double range, Predicate<LivingEntity> filter) {
        return 指向(view,view.getLookAngle(),range,filter);
    }

    public static 视线 指向(Entity view,Vec3 direction,double range,Predicate<LivingEntity> filter) {
        var a = view.getEyePosition();
        var hit = 截取弹道(view,a,a.add(direction.scale(range)),filter);
        return new 视线(a,hit.getLocation(),hit instanceof EntityHitResult e ? e.getEntity().getId() : 0,
                hit instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK
                        ? b.getBlockPos() : null);
    }

    @Nullable
    public static LivingEntity 获取准星指向生物(Entity 视点, double 最大距离, @Nullable Predicate<LivingEntity> 过滤条件) {
        if (视点 == null) return null;
        Vec3 起点 = 视点.getEyePosition();
        HitResult 命中 = 截取弹道(视点, 起点, 起点.add(视点.getLookAngle().scale(最大距离)), 过滤条件);
        return 命中 instanceof EntityHitResult hit ? (LivingEntity) hit.getEntity() : null;
    }

    /** 先以实体可碰撞的方块表面截断线段，再在可见段内按部件碰撞盒选最近生物。 */
    public static HitResult 截取弹道(Entity 来源, Vec3 起点, Vec3 终点, @Nullable Predicate<LivingEntity> 过滤条件) {
        HitResult 最近 = 来源.level().clip(new ClipContext(起点, 终点, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, 来源));
        Vec3 边界 = 最近.getLocation();
        AABB 搜索框 = new AABB(起点, 边界).inflate(1);
        double 最近距离平方 = 起点.distanceToSqr(边界);
        for (Entity 候选 : 来源.level().getEntities(来源, 搜索框, e -> e.isPickable() && !e.isSpectator())) {
            LivingEntity 生物 = 可选生物(来源, 候选, 过滤条件);
            if (生物 == null) continue;
            AABB 盒 = 候选.getBoundingBox().inflate(候选.getPickRadius());
            Vec3 交点 = 盒.contains(起点) ? 起点 : 盒.clip(起点, 边界).orElse(null);
            if (交点 == null) continue;
            double 距离平方 = 起点.distanceToSqr(交点);
            if (距离平方 < 最近距离平方) {
                最近距离平方 = 距离平方;
                最近 = new EntityHitResult(生物, 交点);
            }
        }
        return 最近;
    }

    /** 实体碰撞盒和方块形状都按同一球心轨迹检测。相同时刻由方块遮挡。 */
    public record 阻挡(Vec3 球心, @Nullable LivingEntity 目标) {}

    public static Optional<阻挡> 截取弹道(Player 来源, 球体扫掠 路径, Predicate<LivingEntity> 过滤条件) {
        var 范围 = 路径.范围();
        var 世界 = 来源.level();
        if (!世界.hasChunksAt(BlockPos.containing(范围.minX, 范围.minY, 范围.minZ),
                BlockPos.containing(范围.maxX, 范围.maxY, 范围.maxZ)))
            return Optional.of(new 阻挡(路径.起点(), null));

        class 最近接触 {
            double 时刻 = Double.POSITIVE_INFINITY;
            LivingEntity 目标;
            void 检查(AABB 盒, @Nullable LivingEntity 生物) {
                double 时间 = 路径.首次接触(盒);
                if (时间 >= 时刻) return;
                时刻 = 时间;
                目标 = 生物;
            }
        }
        var 最近 = new 最近接触();
        new 方块碰撞(来源).收集(范围, 盒 -> 最近.检查(盒, null));
        if (最近.时刻 > 0) {
            for (var 候选 : 世界.getEntities(来源, 范围, e -> e.isPickable() && !e.isSpectator())) {
                var 生物 = 可选生物(来源, 候选, 过滤条件);
                if (生物 != null) 最近.检查(候选.getBoundingBox(), 生物);
            }
        }
        return Double.isFinite(最近.时刻) ? Optional.of(new 阻挡(路径.球心(最近.时刻), 最近.目标)) : Optional.empty();
    }

    @Nullable
    private static LivingEntity 可选生物(Entity 来源, Entity 候选, @Nullable Predicate<LivingEntity> 过滤条件) {
        LivingEntity 生物 = 解析为生物(候选);
        if (生物 == null || 生物 == 来源 || !生物.isAlive()) return null;
        return 过滤条件 == null || 过滤条件.test(生物) ? 生物 : null;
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
