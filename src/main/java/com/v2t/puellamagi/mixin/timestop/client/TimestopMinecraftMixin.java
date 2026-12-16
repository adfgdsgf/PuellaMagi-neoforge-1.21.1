// 文件路径: src/main/java/com/v2t/puellamagi/mixin/timestop/TimestopMinecraftMixin.java

package com.v2t.puellamagi.mixin.timestop.client;

import com.v2t.puellamagi.api.timestop.时停;
import com.v2t.puellamagi.system.ability.time.timestop.时停豁免系统;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 仅冻结游戏时间的读取，保留聊天、菜单所用的实时计时器。 */
@Mixin(DeltaTracker.Timer.class)
public abstract class TimestopMinecraftMixin {
    @Inject(method = {"getGameTimeDeltaTicks", "getGameTimeDeltaPartialTick"}, at = @At("HEAD"), cancellable = true)
    private void puellamagi$freezeGameTime(CallbackInfoReturnable<Float> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getTimer() == (Object) this && mc.player != null && mc.level != null
                && ((时停) mc.level).puellamagi$hasActiveTimeStop()
                && 时停豁免系统.应该冻结画面(mc.player)) {
            cir.setReturnValue(0.0F);
        }
    }
}
