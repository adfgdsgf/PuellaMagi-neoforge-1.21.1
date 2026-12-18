package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.api.timestop.时停;
import com.v2t.puellamagi.core.config.通用配置;
import com.v2t.puellamagi.foundation.physics.地面支撑;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import com.v2t.puellamagi.foundation.physics.质量属性;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;

/** MC 对接层。惯性质量只由物体决定。原版伤害击退抗性由原版处理，冻结只限制运动。 */
public final class 实体动力 {
    private 实体动力() {}

    public static 质量属性 物性(Entity e) {
        if (e instanceof 质量属性.载体 body) return body.质量参数();
        // 站立尺寸保留年龄和缩放，但潜行、游泳、睡觉都不会改变同一物体的质量。
        var dimensions = e.getDimensions(Pose.STANDING);
        double width = dimensions.width(), height = dimensions.height();
        return width>0 && height>0 ? 质量属性.盒(width,height,width) : 质量属性.标准方块;
    }

    public static double 质量(Entity e) { return 物性(e).质量(); }

    public static double 逆质量(Entity e) {
        return 时停.是否被冻结(e) ? 0 : 物性(e).逆质量();
    }

    private static Vec3 地面分担(Entity target, Vec3 delta) {
        if (!target.onGround() || target.isPassenger() || target.isInWaterOrBubble()
                || target.isInLava() || target.noPhysics) return delta;
        if (target instanceof Player player) {
            if (!player.isShiftKeyDown() || player.getAbilities().flying || player.isFallFlying()) return delta;
        } else if (!(target instanceof LivingEntity || target instanceof 游离方块)
                || target.getDeltaMovement().horizontalDistanceSqr() > 0) return delta;
        var pos = target.getBlockPosBelowThatAffectsMyMovement();
        var level = target.level();
        if (!level.hasChunkAt(pos)) return delta;
        var floor = level.getBlockState(pos);
        if (floor.isAir()) return delta;
        double slip = floor.getFriction(level,pos,target);
        return target instanceof Player
                ? 地面支撑.分担(delta,target.getGravity(),slip,通用配置.潜行抓地倍率.get())
                : 地面支撑.起滑(delta,target.getGravity(),slip);
    }

    /** 同源外力先合成，避免分股后小冲量被逐次过滤，或各自重复触发抓地与撞击跟踪。 */
    public static final class 合力 {
        private final Map<Entity,Vec3> 增速 = new LinkedHashMap<>();

        private final Map<Entity,Set<Integer>> 相连 = new IdentityHashMap<>();

        public void 相连(Entity a,Entity b) {
            相连.computeIfAbsent(a,key -> new HashSet<>()).add(b.getId());
            相连.computeIfAbsent(b,key -> new HashSet<>()).add(a.getId());
        }

        public void 加入(Entity e, Vec3 delta) {
            if (delta.lengthSqr() > 0) 增速.merge(e,delta,Vec3::add);
        }

        public Vec3 预计速度(Entity e) {
            return e.getDeltaMovement().add(增速.getOrDefault(e,Vec3.ZERO));
        }

        public void 施加(ServerPlayer owner, BooleanSupplier permission,
                       BiPredicate<ServerPlayer, LivingEntity> allowed) {
            增速.forEach((target,delta) -> {
                if (target.isAlive() && target.level() == owner.level())
                    施加增速(owner,target,delta,permission,new 运动体冲撞.许可(allowed,相连.getOrDefault(target,Set.of())));
            });
            增速.clear();
            相连.clear();
        }
    }

    public static void 施加增速(ServerPlayer owner, Entity e, Vec3 delta, BooleanSupplier permission) {
        施加增速(owner,e,delta,permission,运动体冲撞.许可.无);
    }

    static void 施加增速(ServerPlayer owner, Entity e, Vec3 delta, BooleanSupplier permission, 运动体冲撞.许可 contact) {
        if (delta.lengthSqr() < 1e-8 || 时停.是否被冻结(e)) return;
        delta = 地面分担(e, delta);
        if (delta.lengthSqr() < 1e-8) return;
        撞击场.记录(owner, e, delta, permission,contact);
        e.push(delta.x, delta.y, delta.z);
        e.hurtMarked = true;
    }
}
