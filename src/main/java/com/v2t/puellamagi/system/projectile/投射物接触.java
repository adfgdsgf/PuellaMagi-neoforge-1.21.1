package com.v2t.puellamagi.system.projectile;

import com.v2t.puellamagi.api.access.I投射物访问;
import com.v2t.puellamagi.api.timestop.时停;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.weave.实线;
import com.v2t.puellamagi.system.magic.魔力场;
import com.v2t.puellamagi.常量;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import com.v2t.puellamagi.api.access.I箭矢访问;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.foundation.physics.动量偏转;
import net.minecraft.world.phys.Vec3;

/** 原版直线扫掠类投射物。只消费实际接触这一刻的位移，后续运动与命中保持原实体的生命周期。 */
@EventBusSubscriber(modid=常量.MOD_ID)
public final class 投射物接触 {
    private 投射物接触() {}

    private static boolean 飞行中(Projectile shot) {
        if (shot.noPhysics || !shot.isAlive()) return false;
        if (shot instanceof AbstractArrow arrow)
            return !arrow.isNoPhysics() && !((I箭矢访问)arrow).puellamagi$isInGround();
        return shot instanceof ThrowableProjectile || shot instanceof AbstractHurtingProjectile;
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void 飞行(EntityTickEvent.Pre event) {
        if(event.getEntity() instanceof Projectile shot && shot.level() instanceof ServerLevel world
                && (world.hasData(模组附件.在场丝线) || world.hasData(模组附件.世界魔力)) && 推进(world,shot))
            event.setCanceled(true);
    }

    public static boolean 推进(ServerLevel world, Projectile shot) {
        if (!飞行中(shot) || 受控投射物服务.是否受控(shot) || 时停.是否被冻结(shot)) return false;
        var v = shot.getDeltaMovement();
        double speed = v.length();
        if (speed < 1e-6) return false;
        double radius = shot.getBbWidth() * .5;
        var start = shot.position();
        var end = start.add(v);
        boolean 有线=world.hasData(模组附件.在场丝线)
                && world.getData(模组附件.在场丝线).可能接触(new AABB(start,end).inflate(radius));
        if(!有线 && !world.hasData(模组附件.世界魔力)) return false;
        double mass=实体动力.质量(shot);
        var 雾=魔力场.首次接触(world,start,end,v,radius,mass);
        if(!有线 && 雾==null) return false;
        // 只有弹道经过活跃结构才需要查原版命中，先遇到的方块或实体仍由原版处理。
        var until=边界(shot,start,end,radius);
        if(雾!=null && start.distanceToSqr(雾.位置())>=start.distanceToSqr(until)) 雾=null;
        var 线=有线?实线.碰撞(world,start,雾==null?until:雾.位置(),v,radius,mass).orElse(null):null;
        if(线==null && 雾==null) return false;
        var next=线!=null?线.速度():雾.交换().乙速度();
        var point=线!=null?线.位置():雾.位置();
        if(线!=null && 线.穿透()) 改速(shot,next);
        else if(!shot.deflect((projectile,source,random)->改速(projectile,next),null,shot.getOwner(),false))
            return false;
        if(线==null) 雾.确认();
        shot.setPos(point.add(next.normalize().scale(1e-4)));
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
        var stop = ProjectileUtil.getHitResultOnMoveVector(shot, ((I投射物访问)shot)::puellamagi$canHitEntity);
        if (!(stop instanceof EntityHitResult hit)) return stop.getLocation();
        // 原版只给出目标原点，需在原弹道上重求入射点。
        var box = hit.getEntity().getBoundingBox().inflate(radius);
        return box.contains(start) ? start : box.clip(start,end).orElse(end);
    }
}
