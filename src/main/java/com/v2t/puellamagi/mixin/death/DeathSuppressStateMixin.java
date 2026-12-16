package com.v2t.puellamagi.mixin.death;

import com.v2t.puellamagi.system.death.死亡抑制管理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 死亡抑制 · 唯一治本点：让 {@code isDeadOrDying()} 报 false
 *
 * <h3>为什么是这一处（而不是 die）</h3>
 * <p>原版 {@code LivingEntity.hurt} 用 {@code isDeadOrDying()} 决定"这次伤害要不要走死亡流程"。
 * 报 false → {@code die()} <b>压根不被调用</b> → 死亡战报包不下发 → 客户端<b>因此</b>不弹
 * "你死了 / 重生 / 标题屏幕"。</p>
 *
 * <h3>为什么"取消 die"救不了重生界面（两次踩坑的确切原因）</h3>
 * <p>{@code ServerPlayer} <b>重写了 die()</b>，其顺序是：先发死亡消息、先发
 * {@code ClientboundPlayerCombatKillPacket}（=死亡界面），<b>最后</b>才调 {@code super.die()}。
 * 而 {@code LivingEntity.die}（以及 Forge 在其开头触发的 {@code LivingDeathEvent}）
 * 位于那个 super 里 —— <b>拦在那里时界面早已发出</b>。结果就是"界面弹出来了，
 * 但服务端其实没死"：点重生没反应、也不在重生点复活。故那两条路都不可用，
 * 唯一有效的是本处：让 {@code die()} 根本不发生。</p>
 *
 * <h3>为什么是双端而不是只服务端</h3>
 * <p>{@code isDeadOrDying()} <b>两端都会被调用</b>，各有各的后果：服务端决定"要不要走死亡流程"，
 * 客户端决定"要不要把这人画成将死的样子"（倒地 + 泛红）。曾把判据收窄成 {@code ServerPlayer}，
 * 结果客户端照旧把 0 血的人画成尸体 —— 那是一次回归。判 {@code LivingEntity} 交给
 * {@link 死亡抑制管理器} 内部分端（服务端现算、客户端读同步结论），本处不分端。</p>
 *
 * <h3>职责边界</h3>
 * <p>本 Mixin <b>不认识任何具体成因</b>（不知道什么是灵魂宝石、什么是命运回滚），
 * 只问 {@link 死亡抑制管理器}。成因的增减全在源注册表里发生，本文件永不改动。</p>
 */
@Mixin(LivingEntity.class)
public abstract class DeathSuppressStateMixin {

    @Inject(method = "isDeadOrDying", at = @At("HEAD"), cancellable = true)
    private void puellamagi$suppressDeadState(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;

        if (死亡抑制管理器.是否抑制死亡(self)) {
            cir.setReturnValue(false);
        }
    }
}
