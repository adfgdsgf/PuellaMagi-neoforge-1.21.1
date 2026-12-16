// 文件路径: src/main/java/com/v2t/puellamagi/mixin/access/AccessHurtCooldownMixin.java

package com.v2t.puellamagi.mixin.access;

import com.v2t.puellamagi.api.access.I受伤冷却访问;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 暴露 {@code LivingEntity.lastHurt}（protected）给战斗判定使用。
 *
 * <p>为什么需要：力场护盾在 {@code LivingAttackEvent} 阶段就吃掉伤害，
 * 于是原版 {@code hurt} 里那套"无敌帧 + lastHurt 差额"的判定<b>压根不会执行</b>。
 * 护盾必须自己复刻同一条规则，才不会把原版本来会忽略的重叠伤害
 * （燃烧每 tick 的判定、爆炸的多次结算）都算成真实命中。详见 {@link I受伤冷却访问}。</p>
 *
 * <p>纯字段访问，不注入任何逻辑，故不影响其他 mod 对 hurt 的改动。</p>
 */
@Mixin(LivingEntity.class)
public abstract class AccessHurtCooldownMixin implements I受伤冷却访问 {

    @Shadow
    protected float lastHurt;

    @Override
    public float puellamagi$getLastHurt() {
        return this.lastHurt;
    }

    @Override
    public void puellamagi$setLastHurt(float value) {
        this.lastHurt = value;
    }
}
