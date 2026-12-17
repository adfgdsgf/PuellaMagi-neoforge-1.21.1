package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.foundation.physics.地面支撑;
import com.v2t.puellamagi.api.timestop.时停;
import com.v2t.puellamagi.core.config.通用配置;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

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

    public static void 施加增速(ServerPlayer owner, Entity e, Vec3 delta, BooleanSupplier permission) {
        if (delta.lengthSqr() < 1e-8 || 时停.是否被冻结(e)) return;
        delta = 地面分担(e, delta);
        if (delta.lengthSqr() < 1e-8) return;
        撞击场.记录(owner, e, delta, permission);
        e.push(delta.x, delta.y, delta.z);
        e.hurtMarked = true;
    }
}
