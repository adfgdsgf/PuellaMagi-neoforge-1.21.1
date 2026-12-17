package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.api.timestop.时停;
import com.v2t.puellamagi.core.config.通用配置;
import com.v2t.puellamagi.foundation.physics.可用功;
import com.v2t.puellamagi.foundation.physics.地面支撑;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;

/** MC 对接层。固定、冻结或完全抗击退的物体仍能承力，但不因外力改变自身速度。 */
public final class 实体动力 {
    private 实体动力() {}

    public static double 质量(Entity e) {
        return Math.max(.1, e.getBbWidth() * e.getBbWidth() * e.getBbHeight());
    }

    public static double 逆质量(Entity e) {
        if (时停.是否被冻结(e)) return 0;
        double resistance = e instanceof LivingEntity living ? living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) : 0;
        return (1 - Math.clamp(resistance, 0, 1)) / 质量(e);
    }

    private static Vec3 地面分担(Entity target, Vec3 delta) {
        if (!(target instanceof Player player) || !player.isShiftKeyDown() || !player.onGround()
                || player.isPassenger() || player.getAbilities().flying || player.isInWaterOrBubble()
                || player.isInLava() || player.isFallFlying() || player.noPhysics) return delta;
        var pos = player.getBlockPosBelowThatAffectsMyMovement();
        var level = player.level();
        if (!level.hasChunkAt(pos)) return delta;
        var floor = level.getBlockState(pos);
        if (floor.isAir()) return delta;
        return 地面支撑.分担(delta, player.getGravity(), floor.getFriction(level, pos, player), 通用配置.潜行抓地倍率.get());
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

        public void 汇入(合力 total, Map<Entity,可用功> sources) {
            增速.forEach((e,v) -> {
                var source = sources.get(e);
                total.加入(e,source == null ? v : source.取用(total.预计速度(e),v,逆质量(e)));
            });
            相连.forEach((e,ids) -> total.相连.computeIfAbsent(e,key -> new HashSet<>()).addAll(ids));
            增速.clear();
            相连.clear();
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
