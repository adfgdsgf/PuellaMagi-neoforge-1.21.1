package com.v2t.puellamagi.mixin.death.client;

import com.v2t.puellamagi.system.death.死亡抑制管理器;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 死亡抑制 · 客户端表现（一）：不倒地
 *
 * <h3>为什么服务端拦住了还要拦这里</h3>
 * <p>客户端看到血量为 0 就<b>自己</b>跑死亡动画（尸体躺倒 + 视角翻倒），
 * 这与服务端有没有发死亡包无关，是纯本地表现。故必须单独取消 {@code tickDeath}。</p>
 *
 * <p>顺带把 {@code deathTime} 清零：它是动画进度累加器，不清零则抑制解除的那一刻
 * 会从半躺状态突然接上。</p>
 *
 * <p>判据来自服务端同步的结论（{@link 死亡抑制管理器#客户端是否抑制死亡}），
 * 本 Mixin 不认识任何具体成因；且对<b>所有玩家</b>生效——别人倒地也是你看得到的。</p>
 */
@Mixin(LivingEntity.class)
public abstract class DeathSuppressAnimMixin {

    @Shadow
    public int deathTime;

    @Inject(method = "tickDeath", at = @At("HEAD"), cancellable = true)
    private void puellamagi$suppressDeathAnim(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;

        if (!self.level().isClientSide) return;
        if (!(self instanceof Player player)) return;

        if (死亡抑制管理器.客户端是否抑制死亡(player)) {
            this.deathTime = 0;
            ci.cancel();
        }
    }
}
