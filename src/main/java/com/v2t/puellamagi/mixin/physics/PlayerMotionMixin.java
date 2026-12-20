package com.v2t.puellamagi.mixin.physics;

import com.v2t.puellamagi.api.access.I玩家位移;
import com.v2t.puellamagi.system.magic.魔力场;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 静止时客户端会省略位置包。记录原版接收移动的时间与终点，不改动原版速度。 */
@Mixin(ServerPlayer.class)
abstract class PlayerMotionMixin implements I玩家位移 {
    @Unique private int puellamagi$motionTick;
    @Unique private Vec3 puellamagi$motionEnd;

    @Inject(method = "setKnownMovement", at = @At("RETURN"))
    private void puellamagi$received(Vec3 movement, CallbackInfo ci) {
        var player = (ServerPlayer)(Object)this;
        puellamagi$motionTick = player.tickCount;
        puellamagi$motionEnd = player.position();
    }

    /** 玩家移动包到这里已经被原版接受。上一包保留了最后一步被地面裁剪前的落速。 */
    @Inject(method = "doCheckFallDamage", at = @At("HEAD"))
    private void puellamagi$land(double x, double y, double z, boolean grounded, CallbackInfo ci) {
        var player = (ServerPlayer)(Object)this;
        if (!grounded || player.fallDistance <= 0 || y > 0) return;
        var start = player.position().subtract(x,y,z);
        double last = player.tickCount - puellamagi$motionTick <= 1 && start.equals(puellamagi$motionEnd)
                ? player.getKnownMovement().y : y;
        魔力场.脚下受载(player, Math.min(last,y));
    }

    @Override public Vec3 puellamagi$recentMotion() {
        var player = (ServerPlayer)(Object)this;
        // 处理移动包与实体 tick 之间可能跨过一次 tickCount 递增。传送后旧位移立即失效。
        return player.tickCount - puellamagi$motionTick <= 1 && player.position().equals(puellamagi$motionEnd)
                ? player.getKnownMovement() : Vec3.ZERO;
    }
}
