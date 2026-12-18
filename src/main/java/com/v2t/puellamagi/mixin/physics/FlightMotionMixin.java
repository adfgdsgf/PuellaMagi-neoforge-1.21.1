package com.v2t.puellamagi.mixin.physics;

import com.v2t.puellamagi.api.access.I玩家位移;
import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 玩家位移已经由服务端校验。避免再跑一遍创造飞行阻尼把横向速度抹掉，外力从已接受的运动继续叠加。 */
@Mixin(Player.class)
public abstract class FlightMotionMixin {
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void puellamagi$acceptedFlight(Vec3 input, CallbackInfo ci) {
        if (!((Object)this instanceof ServerPlayer player)) return;
        if (!player.hasData(模组附件.飞行动力) || !player.getAbilities().flying || player.isPassenger() || player.isSpectator()) return;
        if (!player.hurtMarked) player.setDeltaMovement(I玩家位移.读取(player));
        player.resetFallDistance();
        ci.cancel();
    }
}
