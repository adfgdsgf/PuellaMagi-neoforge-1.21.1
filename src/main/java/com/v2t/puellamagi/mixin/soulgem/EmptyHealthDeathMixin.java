// 文件路径: src/main/java/com/v2t/puellamagi/mixin/soulgem/EmptyHealthDeathMixin.java

package com.v2t.puellamagi.mixin.soulgem;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.foundation.world.致命伤害判定;
import com.v2t.puellamagi.system.series.impl.灵魂宝石系列;
import com.v2t.puellamagi.system.soulgem.effect.假死状态处理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 死亡拦截 Mixin
 *
 * 职责：拦截 die() 防止真正死亡
 * 例外：致命伤害（/kill、虚空）时允许死亡
 */
@Mixin(LivingEntity.class)
public abstract class EmptyHealthDeathMixin {

    @Inject(
            method = "die",
            at = @At("HEAD"),
            cancellable = true
    )
    private void puellamagi$onDie(DamageSource source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;

        if (!(self instanceof ServerPlayer player)) return;
        if (player.level().isClientSide) return;

        if (!灵魂宝石系列.是否属于(player)) return;

        if (玩家能力.应该跳过限制(player)) return;

        // 致命伤害：允许死亡，清除标记
        if (致命伤害判定.绕过无敌(source) || 假死状态处理器.是致命伤害中(player.getUUID())) {
            假死状态处理器.清除致命伤害标记(player.getUUID());
            return;  // 不拦截，让玩家正常死亡
        }

        // 取消死亡（进入假死）
        ci.cancel();
    }
}
