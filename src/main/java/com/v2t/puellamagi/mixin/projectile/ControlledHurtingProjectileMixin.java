// 文件路径: src/main/java/com/v2t/puellamagi/mixin/projectile/ControlledHurtingProjectileMixin.java

package com.v2t.puellamagi.mixin.projectile;

import com.v2t.puellamagi.system.projectile.受控投射物服务;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 火球类投射物（{@link AbstractHurtingProjectile}）的 tick 接管。
 *
 * <h2>这一类为什么必须单独处理</h2>
 * 火球<b>不靠 {@code deltaMovement} 前进</b>，而是每 tick 用
 * {@code xPower/yPower/zPower} 给自己重新加速。只把速度压成 0，
 * 它下一 tick 就又自己动起来了——"明明已经清了速度却还是会飞"，
 * 成因就在这里。
 *
 * <p>接管 tick 之后这条自主加速的路被彻底切断；而
 * {@code 受控投射物服务} 仍会把 power 清零，作为第二道保险
 * （万一别的代码路径调到了它的位移）。释放时 power 会按新方向还原，
 * 否则火球会变成一颗无动力的石头直直坠落。</p>
 */
@Mixin(value = AbstractHurtingProjectile.class, priority = 900)
public abstract class ControlledHurtingProjectileMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void puellamagi$受控接管(CallbackInfo ci) {
        if (受控投射物服务.每tick维持((AbstractHurtingProjectile) (Object) this)) {
            ci.cancel();
        }
    }
}
