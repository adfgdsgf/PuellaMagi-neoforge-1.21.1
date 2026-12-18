package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.system.destruction.切割结算;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** 保留已有调用入口，斩击与线切入共用切割伤害类型。 */
public final class 斩击伤害类型 {
    private 斩击伤害类型() {}
    public static final ResourceKey<DamageType> SLASH = 切割结算.类型;
    public static DamageSource 创建(Level level, Entity attacker) { return 切割结算.伤害源(level,attacker); }
}
