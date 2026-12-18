package com.v2t.puellamagi.mixin.destruction;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.v2t.puellamagi.system.destruction.结构损伤;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class PeacefulRecoveryMixin {
    @WrapWithCondition(method="aiStep",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Player;heal(F)V"))
    private boolean puellamagi$canRecover(Player player,float amount) {
        return 结构损伤.允许自然恢复(player);
    }
}
