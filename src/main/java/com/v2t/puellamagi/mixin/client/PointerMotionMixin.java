package com.v2t.puellamagi.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.v2t.puellamagi.client.input.指向输入;
import com.v2t.puellamagi.foundation.input.指向移动;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 原版已应用灵敏度与反转设置。拖动取转向前的输入，完整划动取视角实际走过的角度。 */
@Mixin(MouseHandler.class)
public abstract class PointerMotionMixin {
    // Entity.turn 将转向单位换算为角度的比例。
    private static final float PUELLAMAGI_DEGREES = .15f;

    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void puellamagi$turn(LocalPlayer player, double x, double y, Operation<Void> original, double seconds) {
        if (指向输入.接管选择(player,x * PUELLAMAGI_DEGREES)) return;
        if (指向输入.划动中()) {
            float yaw = player.getYRot(), pitch = player.getXRot();
            original.call(player, x, y);
            指向输入.记录划动(player, new 指向移动(Mth.wrapDegrees(player.getYRot() - yaw), player.getXRot() - pitch, seconds));
        } else {
            boolean drag = 指向输入.拖动中() && 指向输入.接管纵轴(new 指向移动(x * PUELLAMAGI_DEGREES, y * PUELLAMAGI_DEGREES, seconds));
            original.call(player, x, drag ? 0.0 : y);
        }
    }
}
