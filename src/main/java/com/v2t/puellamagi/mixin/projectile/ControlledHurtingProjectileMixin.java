// 文件路径: src/main/java/com/v2t/puellamagi/mixin/projectile/ControlledHurtingProjectileMixin.java

package com.v2t.puellamagi.mixin.projectile;

import com.v2t.puellamagi.system.projectile.受控投射物服务;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 受控期间暂停火球的自主推进和命中。释放时由受控服务恢复原加速度大小。 */
@Mixin(value = AbstractHurtingProjectile.class, priority = 900)
public abstract class ControlledHurtingProjectileMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void puellamagi$受控接管(CallbackInfo ci) {
        if (受控投射物服务.每tick维持((AbstractHurtingProjectile) (Object) this)) {
            ci.cancel();
        }
    }
}
