package com.v2t.puellamagi.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.v2t.puellamagi.client.input.指向输入;
import com.v2t.puellamagi.foundation.input.指向移动;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 原版已应用灵敏度与反转设置。先分派手势，再按玩家设置保留镜头转向。 */
@Mixin(MouseHandler.class)
public abstract class PointerMotionMixin {
    // Entity.turn 将转向单位换算为角度的比例。
    private static final float PUELLAMAGI_DEGREES = .15f;

    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void puellamagi$turn(LocalPlayer player, double x, double y, Operation<Void> original, double seconds) {
        var delta = new 指向移动(x * PUELLAMAGI_DEGREES, y * PUELLAMAGI_DEGREES, seconds);
        double follow = 指向输入.鼠标移动(player,delta);
        if (follow > 0) original.call(player,x*follow,y*follow);
    }
}
