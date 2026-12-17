package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.core.config.通用配置;
import com.v2t.puellamagi.foundation.physics.接触运动;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;

/** 只扫已发生的位移。取首次进入的身体接触面，重叠、擦身、离开和传送不重复结算。 */
public final class 运动体冲撞 {
    private 运动体冲撞() {}

    /** 来源只提供交互许可。两个直接相连的端点互不作为冲撞目标。 */
    public record 许可(BiPredicate<ServerPlayer,LivingEntity> 过滤, Set<Integer> 排除) {
        static final 许可 无 = new 许可((p,e) -> false,Set.of());
        public 许可 { 排除 = Set.copyOf(排除); }
        boolean 允许(ServerPlayer owner, LivingEntity e) {
            return e != owner && !owner.isAlliedTo(e) && !排除.contains(e.getId()) && 过滤.test(owner,e);
        }
    }

    /** 扫掠范围取实际位移，动量只计仍随实体运动的外力余速。 */
    public static void 扫过(ServerPlayer owner, Entity body, Vec3 from, Vec3 delta, Vec3 carried,
                           许可 allowed, BooleanSupplier breakBlocks) {
        var to = from.add(delta);
        var box = body.getBoundingBox().move(to.subtract(body.getBoundingBox().getCenter()));
        double safe = 通用配置.安全碰撞速度.get();
        if (carried.lengthSqr() <= safe*safe) return;
        var world = owner.serverLevel();
        LivingEntity victim = null;
        Vec3 normal = Vec3.ZERO;
        double nearest = Double.POSITIVE_INFINITY;
        for (var e : world.getEntitiesOfClass(LivingEntity.class,box.expandTowards(delta.reverse()),
                e -> e != body && allowed.允许(owner,e))) {
            var expanded = e.getBoundingBox().inflate(box.getXsize()/2,box.getYsize()/2,box.getZsize()/2);
            if (expanded.contains(from)) continue;
            var hit = AABB.clip(List.of(expanded),from,to,BlockPos.ZERO);
            if (hit == null || !e.hasLineOfSight(body)) continue;
            double distance = from.distanceToSqr(hit.getLocation());
            if (distance >= nearest) continue;
            nearest = distance;
            normal = Vec3.atLowerCornerOf(hit.getDirection().getOpposite().getNormal());
            victim = e;
        }
        if (victim == null) return;
        if (carried.dot(normal) <= 0) return;
        var contact = 接触运动.计算(carried,victim.getDeltaMovement(),normal);
        double a = 实体动力.逆质量(body), b = 实体动力.逆质量(victim);
        if (a+b <= 0) return;
        double energy = contact.撞停能量(1/(a+b),safe);
        if (energy <= 0) return;
        var impulse = normal.scale(contact.法向速度()/(a+b));
        float damage = (float)(energy*通用配置.单位冲击伤害.get());
        if (damage > 0 && !victim.hurt(world.damageSources().thrown(body,owner),damage)) return;
        实体动力.施加增速(owner,victim,impulse.scale(b),breakBlocks,new 许可(allowed.过滤(),Set.of(body.getId())));
        实体动力.施加增速(owner,body,impulse.scale(-a),breakBlocks,allowed);
    }
}
