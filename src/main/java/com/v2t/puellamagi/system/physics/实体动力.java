package com.v2t.puellamagi.system.physics;

import com.v2t.puellamagi.system.ability.time.timestop.时停管理器;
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
        if (时停管理器.是否被冻结(e)) return 0;
        double resistance = e instanceof LivingEntity living ? living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) : 0;
        return (1 - Math.clamp(resistance, 0, 1)) / 质量(e);
    }

    public static void 施加增速(ServerPlayer owner, Entity e, Vec3 delta, BooleanSupplier permission) {
        if (delta.lengthSqr() < 1e-8 || 时停管理器.是否被冻结(e)) return;
        撞击场.记录(owner, e, delta, permission);
        e.push(delta.x, delta.y, delta.z);
        e.hurtMarked = true;
    }
}
