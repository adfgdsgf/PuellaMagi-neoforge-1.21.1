package com.v2t.puellamagi.mixin.epitaph;

import com.v2t.puellamagi.system.ability.time.epitaph.时删触发器;
import com.v2t.puellamagi.foundation.world.致命伤害判定;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 致命伤 → 时删触发源（只拦截转发，不含业务逻辑）
 *
 * <h3>职责边界</h3>
 * <p>本 Mixin 只做三件事：确认是服务端玩家、问 {@link 致命伤害判定} 这一击是否致命、
 * 把事实转报 {@link 时删触发器}。<b>不判断玩家处在什么阶段</b>、不判断该不该进时删——
 * 那些全归时删触发器（唯一入口），否则每加一个触发源就会多一份阶段判断。</p>
 *
 * <h3>为什么挂在 RETURN 而非 HEAD</h3>
 * <p>判据是「血量已归零」这个<b>事实</b>，必须等伤害结算完（护甲/吸收都算过）才成立。
 * 详见 {@link 致命伤害判定} 的判据说明。</p>
 *
 * <h3>为什么不动假死系统</h3>
 * <p>本 Mixin <b>不 cancel、不改血量、不干涉死亡流程</b>——伤害照常结算，之后真死还是假死
 * 完全由既有系统决定。它只是在「本来会要命」这一刻额外通知一声。
 * 预知的致命伤回溯与假死是两条互不关联的线，这里刻意不让它们耦合。</p>
 *
 * <h3>重复触发是安全的</h3>
 * <p>被假死接住的玩家会停在 0 血，之后每次受伤都满足「血量归零」→ 本方法会反复通知。
 * 时删触发器对此天然幂等：首次已把阶段推进到「等待回放」，后续通知只是重复登记同一意图。
 * 故此处<b>不加去重标记</b>——加了反而要维护它的清理时机，凭空多一处状态。</p>
 */
@Mixin(LivingEntity.class)
public abstract class EpitaphFatalDamageMixin {

    @Inject(method = "hurt", at = @At("RETURN"))
    private void puellamagi$fatalDamageTriggersErasure(DamageSource source, float amount,
                                                       CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;

        // 只在服务端、只对玩家（时删是玩家能力）
        if (!(self instanceof ServerPlayer player)) return;
        if (player.level().isClientSide) return;

        // 这一击是否要了命（伞形判据，不区分之后真死/假死）
        if (!致命伤害判定.已发生致命伤害(player)) return;

        // 阶段分流、能不能进、要不要强制收束全组，全归触发器
        时删触发器.请求进入时删(player, 时删触发器.触发原因.致命伤);
    }
}
