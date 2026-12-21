package com.v2t.puellamagi.foundation.world;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

/**
 * 已有独立结算周期的无冲击伤害。保留原来的伤害类型、施加者和抗性判定。
 * 仅本次接触跳过原版冷却读写，其他来源仍沿用自己的受击窗口。
 */
public final class 持续伤害 extends DamageSource {
    public 持续伤害(DamageSource 来源) {
        super(来源.typeHolder(),来源.getDirectEntity(),来源.getEntity(),来源.sourcePositionRaw());
    }

    @Override public boolean is(TagKey<DamageType> 标签) {
        return 标签==DamageTypeTags.BYPASSES_COOLDOWN || 标签==DamageTypeTags.NO_KNOCKBACK
                || 标签==DamageTypeTags.NO_IMPACT || super.is(标签);
    }
}
