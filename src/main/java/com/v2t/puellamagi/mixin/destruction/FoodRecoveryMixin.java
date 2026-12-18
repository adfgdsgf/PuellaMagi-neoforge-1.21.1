package com.v2t.puellamagi.mixin.destruction;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.v2t.puellamagi.system.destruction.结构损伤;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 在饱食度进入治疗分支前判断，避免未治疗却消耗饱食度。 */
@Mixin(FoodData.class)
abstract class FoodRecoveryMixin {
    @ModifyExpressionValue(method="tick",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Player;isHurt()Z"))
    private boolean puellamagi$canRecover(boolean hurt, Player player) {
        return hurt && 结构损伤.允许自然恢复(player);
    }
}
