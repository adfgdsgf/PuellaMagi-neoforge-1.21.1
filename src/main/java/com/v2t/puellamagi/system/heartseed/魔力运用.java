package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.core.config.心之种配置;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

final class 魔力运用 {
    private 魔力运用() {}
    private static final DustParticleOptions 微光 = new DustParticleOptions(new Vector3f(.4f, .9f, 1f), .4f);

    /** 仅向施术者标出魔法少女和敌对生物的方位，不修改目标的发光状态。 */
    static void 感知(ServerPlayer p, boolean announce) {
        int radius = 心之种配置.半径.get();
        var world = p.serverLevel();
        var targets = world.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius),
                e -> e != p && e.isAlive() && !e.isSpectator() && e.distanceToSqr(p) <= radius * radius
                        && (e instanceof Enemy || (e instanceof Player other && 玩家能力.是否已变身(other))));
        if (!targets.isEmpty()) 基础技能.魔力感知.反馈(p, 1);
        var eye = p.getEyePosition();
        double nearest = Double.POSITIVE_INFINITY;
        for (var e : targets) {
            nearest = Math.min(nearest, p.distanceTo(e));
            var mark = eye.add(e.getEyePosition().subtract(eye).normalize().scale(1.5));
            world.sendParticles(p, 微光, true, mark.x, mark.y, mark.z, 2, .01, .01, .01, 0);
        }
        if (announce) p.displayClientMessage(targets.isEmpty() ? Component.translatable("heart.sense_empty")
                : Component.translatable("heart.sense", targets.size(), Math.round(nearest)), true);
    }
}
