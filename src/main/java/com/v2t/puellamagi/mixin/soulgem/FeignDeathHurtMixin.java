package com.v2t.puellamagi.mixin.soulgem;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.foundation.world.致命伤害判定;
import com.v2t.puellamagi.system.series.impl.灵魂宝石系列;
import com.v2t.puellamagi.system.soulgem.effect.假死环境保护管理器;
import com.v2t.puellamagi.system.soulgem.effect.假死状态处理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 灵魂宝石系玩家的假死伤害流程接入。
 *
 * <p>本 Mixin 只负责把原版伤害流程接入假死领域；假死状态和环境保护分别由各自管理器持有。</p>
 */
@Mixin(LivingEntity.class)
public abstract class FeignDeathHurtMixin {

    @Unique
    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/EmptyHealth");

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void puellamagi$onHurtHead(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;

        if (!(self instanceof Player player)) return;
        if (!灵魂宝石系列.是否属于(player)) return;
        if (玩家能力.应该跳过限制(player)) return;

        if (致命伤害判定.绕过无敌(source)) {
            假死状态处理器.标记致命伤害(player.getUUID());
            LOGGER.info("玩家 {} 受到致命伤害 {}，标记放行",
                    player.getName().getString(), source.type().msgId());
            return;
        }

        if (player instanceof ServerPlayer serverPlayer
                && 假死环境保护管理器.是否保护(serverPlayer, source)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "hurt", at = @At("RETURN"))
    private void puellamagi$onHurtReturn(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;

        if (!(self instanceof ServerPlayer player)) return;
        if (!灵魂宝石系列.是否属于(player)) return;
        if (玩家能力.应该跳过限制(player)) return;
        if (假死状态处理器.是致命伤害中(player.getUUID())) return;

        if (player.getHealth() <= 0) {
            假死环境保护管理器.记录环境伤害(player, source);

            if (!假死状态处理器.是否空血假死(player)) {
                LOGGER.info("玩家 {} 血量归零，进入空血假死", player.getName().getString());
                假死状态处理器.因空血进入假死(player);
            }
        }
    }
}
