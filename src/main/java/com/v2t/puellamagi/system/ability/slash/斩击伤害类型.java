// 文件路径: src/main/java/com/v2t/puellamagi/system/slash/斩击伤害类型.java

package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.常量;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * 斩击伤害类型定义
 *
 * 自定义的斩击伤害类型，替代临时使用的 magic() 伤害源
 * 对应 data/puellamagi/damage_type/slash.json
 *
 * 特性：
 * - 不产生饥饿消耗（exhaustion=0.1，极低）
 * - 伤害不随距离衰减（scaling=never）
 * - 绕过原版攻击无敌帧（通过代码控制）
 */
public final class 斩击伤害类型 {
    private 斩击伤害类型() {}

    /** 斩击伤害类型的注册键 */
    public static final ResourceKey<DamageType> SLASH = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "slash")
    );

    /**
     * 创建斩击伤害源
     *
     * @param level 世界实例（用于获取注册表）
     * @param attacker 攻击者实体
     * @return 斩击伤害源
     */
    public static DamageSource 创建(Level level, Entity attacker) {
        return new DamageSource(
                level.registryAccess()
                        .registryOrThrow(Registries.DAMAGE_TYPE)
                        .getHolderOrThrow(SLASH),
                attacker
        );
    }
}
