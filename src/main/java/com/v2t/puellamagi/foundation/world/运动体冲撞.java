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
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** 只扫已发生的位移。取首次进入的身体接触面，重叠、擦身、离开和传送不重复结算。 */
public final class 运动体冲撞 {
    private 运动体冲撞() {}

    public static void 扫过(ServerPlayer owner, Entity body, Vec3 from, double reach,
                           Predicate<LivingEntity> allowed, BooleanSupplier breakBlocks) {
        var box = body.getBoundingBox();
        var to = box.getCenter();
        var delta = to.subtract(from);
        double safe = 通用配置.安全碰撞速度.get();
        if (delta.lengthSqr() <= safe*safe || delta.lengthSqr() > reach*reach) return;
        var world = owner.serverLevel();
        LivingEntity victim = null;
        Vec3 normal = Vec3.ZERO;
        double nearest = Double.POSITIVE_INFINITY;
        for (var e : world.getEntitiesOfClass(LivingEntity.class,box.expandTowards(delta.reverse()),
                e -> e != body && e != owner && !owner.isAlliedTo(e) && allowed.test(e))) {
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
        var contact = 接触运动.计算(delta,victim.getDeltaMovement(),normal);
        double a = 实体动力.逆质量(body), b = 实体动力.逆质量(victim);
        if (a+b <= 0) return;
        double energy = contact.撞停能量(1/(a+b),safe);
        if (energy <= 0) return;
        var impulse = normal.scale(contact.法向速度()/(a+b));
        float damage = (float)(energy*通用配置.单位冲击伤害.get());
        if (damage > 0 && !victim.hurt(world.damageSources().thrown(body,owner),damage)) return;
        实体动力.施加增速(owner,victim,impulse.scale(b),breakBlocks);
        实体动力.施加增速(owner,body,impulse.scale(-a),breakBlocks);
    }
}
