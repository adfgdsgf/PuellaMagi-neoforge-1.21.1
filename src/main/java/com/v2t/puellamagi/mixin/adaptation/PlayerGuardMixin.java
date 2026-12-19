package com.v2t.puellamagi.mixin.adaptation;

import com.v2t.puellamagi.core.event.本次防护;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class PlayerGuardMixin extends LivingEntity {
    protected PlayerGuardMixin(EntityType<? extends LivingEntity> type, Level level) { super(type, level); }

    @Inject(method = "actuallyHurt", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/neoforged/neoforge/common/CommonHooks;onLivingDamagePre(Lnet/minecraft/world/entity/LivingEntity;Lnet/neoforged/neoforge/common/damagesource/DamageContainer;)F", remap = false))
    private void puella$confirmGuard(DamageSource source, float amount, CallbackInfo ci) {
        var current = damageContainers.peek();
        var guard = 本次防护.查询(current);
        if (guard == null) return;
        guard.确认(current.getNewDamage());
        if (guard.完全挡下()) ci.cancel();
        else if (guard.磨损() > 0) hurtArmor(source, guard.磨损());
    }
}
