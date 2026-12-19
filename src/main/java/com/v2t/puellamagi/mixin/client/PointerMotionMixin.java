package com.v2t.puellamagi.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.v2t.puellamagi.client.input.指向输入;
import com.v2t.puellamagi.foundation.input.指向移动;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 窗口光标接收桌面位移，角度手势接收原版处理后的视角位移。 */
@Mixin(MouseHandler.class)
public abstract class PointerMotionMixin {
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void puellamagi$cursor(double seconds, CallbackInfo ci) {
        if (指向输入.窗口移动((MouseHandler)(Object)this)) ci.cancel();
    }

    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void puellamagi$turn(LocalPlayer player, double x, double y, Operation<Void> original, double seconds) {
        var delta = new 指向移动(x * 指向移动.单位角度, y * 指向移动.单位角度, seconds);
        double follow = 指向输入.鼠标移动(player,delta);
        if (follow > 0) original.call(player,x*follow,y*follow);
    }
}
