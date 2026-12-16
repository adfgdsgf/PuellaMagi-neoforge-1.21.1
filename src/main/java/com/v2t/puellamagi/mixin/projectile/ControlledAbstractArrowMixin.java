// 文件路径: src/main/java/com/v2t/puellamagi/mixin/projectile/ControlledAbstractArrowMixin.java

package com.v2t.puellamagi.mixin.projectile;

import com.v2t.puellamagi.system.projectile.受控投射物服务;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 箭矢类投射物的 tick 接管。
 *
 * <h2>为什么必须在这里 cancel，而不是在 {@code Projectile} 基类</h2>
 * {@code AbstractArrow.tick()} 自己完成全部位移：摩擦、重力、射线检测、
 * {@code setPos}。基类 {@code Projectile.tick()} 里几乎没有位移逻辑。
 * 因此在基类上 cancel 等于什么都没拦住——这正是过去"外部表每 tick 把它拉回来"
 * 却仍然会被弹开的原因：位移已经发生过了，我们只是在事后擦屁股。
 *
 * <p>在这里 HEAD cancel，则受控期间箭矢<b>根本不动</b>，
 * 没有需要纠正的位移，也就没有抽动与弹开。</p>
 *
 * <h2>为什么 priority 调低（=更早执行）</h2>
 * 时停系统也在 {@code AbstractArrow.tick()} 的 HEAD 上 cancel。两者都是
 * "让它别动"的守卫，谁先谁后都不至于出错，但受控是<b>更强的约束</b>
 * （时停只是慢放/冻结当前帧，受控还要维持锁定朝向与清零自主动力），
 * 故让它先判定：{@code priority} 数值越小越先应用，注入的回调也越靠前。
 */
@Mixin(value = AbstractArrow.class, priority = 900)
public abstract class ControlledAbstractArrowMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void puellamagi$受控接管(CallbackInfo ci) {
        if (受控投射物服务.每tick维持((AbstractArrow) (Object) this)) {
            ci.cancel();
        }
    }
}
