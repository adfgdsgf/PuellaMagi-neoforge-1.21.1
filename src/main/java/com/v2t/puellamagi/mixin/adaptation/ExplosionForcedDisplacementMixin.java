package com.v2t.puellamagi.mixin.adaptation;

import com.v2t.puellamagi.system.adaptation.适应管理器;
import com.v2t.puellamagi.system.adaptation.content.explosion.爆炸适应内容;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 在原版爆炸冲量写入点缩放玩家受到的爆炸强制位移。 */
@Mixin(Explosion.class)
public abstract class ExplosionForcedDisplacementMixin {
    @Redirect(
            method = "explode",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"
            ),
            require = 1
    )
    private void scaleExplosionImpulse(Entity entity, Vec3 originalVelocity) {
        if (!(entity instanceof ServerPlayer player)) {
            entity.setDeltaMovement(originalVelocity);
            return;
        }

        double progress = 适应管理器.获取状态(player, 爆炸适应内容.现象ID)
                .map(爆炸适应内容::获取强制位移进度)
                .orElse(0.0D);
        if (progress <= 0.0D) {
            entity.setDeltaMovement(originalVelocity);
            return;
        }

        Vec3 previousVelocity = entity.getDeltaMovement();
        Vec3 explosionImpulse = originalVelocity.subtract(previousVelocity);
        Vec3 scaledVelocity = previousVelocity.add(explosionImpulse.scale(
                com.v2t.puellamagi.system.adaptation.适应时长规则.计算伤害剩余比例(progress)));
        entity.setDeltaMovement(scaledVelocity);
    }

    @Redirect(
            method = "explode",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
            ),
            require = 1
    )
    private Object scaleExplosionImpulsePacket(java.util.Map<Object, Object> hitPlayers,
                                               Object playerObject, Object impulseObject) {
        if (!(playerObject instanceof ServerPlayer player)
                || !(impulseObject instanceof Vec3 impulse)) {
            return hitPlayers.put(playerObject, impulseObject);
        }

        double progress = 适应管理器.获取状态(player, 爆炸适应内容.现象ID)
                .map(爆炸适应内容::获取强制位移进度)
                .orElse(0.0D);
        if (progress <= 0.0D) return hitPlayers.put(playerObject, impulseObject);

        Vec3 缩放冲量 = impulse.scale(
                com.v2t.puellamagi.system.adaptation.适应时长规则.计算伤害剩余比例(progress));
        return hitPlayers.put(playerObject, 缩放冲量);
    }
}
