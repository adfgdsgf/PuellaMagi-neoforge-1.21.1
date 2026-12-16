// 文件路径: src/main/java/com/v2t/puellamagi/mixin/projectile/ControlledThrowableProjectileMixin.java

package com.v2t.puellamagi.mixin.projectile;

import com.v2t.puellamagi.system.projectile.受控投射物服务;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 抛掷物（雪球、鸡蛋、末影珍珠、药水瓶、附魔之瓶等）的 tick 接管。
 *
 * <p>{@link ThrowableProjectile#tick()} 同样自己完成位移与命中检测，
 * 故与箭矢一样需要在 HEAD 处 cancel。三个子类各一份 Mixin 而不是想办法
 * 用一份覆盖：这三条 {@code tick()} 是<b>各自独立</b>的实现，
 * 没有共同的可注入点，硬凑只会得到更脆的注入。</p>
 */
@Mixin(value = ThrowableProjectile.class, priority = 900)
public abstract class ControlledThrowableProjectileMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void puellamagi$受控接管(CallbackInfo ci) {
        if (受控投射物服务.每tick维持((ThrowableProjectile) (Object) this)) {
            ci.cancel();
        }
    }
}
