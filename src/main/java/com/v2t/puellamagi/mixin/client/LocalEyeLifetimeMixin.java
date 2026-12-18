package com.v2t.puellamagi.mixin.client;

import com.v2t.puellamagi.system.destruction.身体死亡;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(LocalPlayer.class)
abstract class LocalEyeLifetimeMixin {
    @ModifyConstant(method="tickDeath",constant=@Constant(intValue=20))
    private int puellamagi$trackingTime(int vanilla) {
        return com.v2t.puellamagi.client.animation.切割死亡镜头.生效()
                ? Math.max(vanilla,身体死亡.观察刻数) : vanilla;
    }
}
