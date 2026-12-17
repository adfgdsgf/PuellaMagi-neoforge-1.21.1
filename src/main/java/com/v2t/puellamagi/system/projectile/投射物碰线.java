package com.v2t.puellamagi.system.projectile;

import com.v2t.puellamagi.api.access.IProjectileAccess;
import com.v2t.puellamagi.api.timestop.时停;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.heartseed.weave.实线;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import com.v2t.puellamagi.api.access.IAbstractArrowAccess;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.foundation.physics.动量偏转;
import net.minecraft.world.phys.Vec3;

/** 原版直线扫掠类投射物。只消费实际接触这一刻的位移，后续运动与命中保持原实体的生命周期。 */
public final class 投射物碰线 {
    private 投射物碰线() {}

    private static boolean 飞行中(Projectile shot) {
        if (shot.noPhysics || !shot.isAlive()) return false;
        if (shot instanceof AbstractArrow arrow)
            return !arrow.isNoPhysics() && !((IAbstractArrowAccess)arrow).puellamagi$isInGround();
        return shot instanceof ThrowableProjectile || shot instanceof AbstractHurtingProjectile;
    }

    public static boolean 推进(ServerLevel world, Projectile shot) {
        if (!飞行中(shot) || 受控投射物服务.是否受控(shot) || 时停.是否被冻结(shot)) return false;
        var v = shot.getDeltaMovement();
        double speed = v.length();
        if (speed < 1e-6) return false;
        double radius = shot.getBbWidth() * .5;
        var start = shot.position();
        var end = start.add(v);
        if (!world.getData(ModCapabilities.在场丝线).可能接触(new AABB(start,end).inflate(radius))) return false;
        var until = 边界(shot,start,end,radius);
        var result = 实线.碰撞(world,start,until,v,radius,实体动力.质量(shot)).orElse(null);
        if (result == null) return false;
        var next = result.速度();
        if (result.穿透()) {
            改速(shot,next);
        } else if (!shot.deflect((projectile,source,random) -> 改速(projectile,next),null,shot.getOwner(),false)) {
            return false;
        }
        shot.setPos(result.位置().add(next.normalize().scale(1e-4)));
        shot.hasImpulse = true;
        shot.hurtMarked = true;
        return true;
    }

    private static void 改速(Projectile shot, Vec3 velocity) {
        shot.setDeltaMovement(velocity);
        var angles = 动量偏转.求朝向角(velocity);
        if (angles == null) return;
        shot.setYRot(angles[0]);
        shot.setXRot(angles[1]);
        shot.yRotO = angles[0];
        shot.xRotO = angles[1];
    }

    private static Vec3 边界(Projectile shot,Vec3 start,Vec3 end,double radius) {
        var stop = ProjectileUtil.getHitResultOnMoveVector(shot, ((IProjectileAccess)shot)::puellamagi$canHitEntity);
        if (!(stop instanceof EntityHitResult hit)) return stop.getLocation();
        // 原版只给出目标原点，需在原弹道上重求入射点。
        var box = hit.getEntity().getBoundingBox().inflate(radius);
        return box.contains(start) ? start : box.clip(start,end).orElse(end);
    }
}
