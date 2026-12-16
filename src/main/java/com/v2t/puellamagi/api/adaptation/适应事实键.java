package com.v2t.puellamagi.api.adaptation;

import net.minecraft.resources.ResourceLocation;

/** 适应事实使用的稳定键名。内容模块应引用这些键，不直接散落字符串。 */
public final class 适应事实键 {
    public static final ResourceLocation 后果_实际扣血 = 特征("health_deducted");
    public static final ResourceLocation 后果_生命损失 = 特征("health_loss");
    public static final ResourceLocation 后果_强制位移 = 特征("forced_displacement");
    public static final ResourceLocation 后果_视觉受限 = 特征("limited_vision");
    public static final ResourceLocation 来源_黑暗 = 特征("darkness");
    public static final ResourceLocation 来源_未知 = 特征("unknown");
    public static final ResourceLocation 来源_火焰 = 特征("fire");
    public static final ResourceLocation 来源_爆炸 = 特征("explosion");
    public static final ResourceLocation 来源_投射物 = 特征("projectile");
    public static final ResourceLocation 来源_重力 = 特征("gravity");
    public static final ResourceLocation 来源_冻结 = 特征("freezing");
    public static final ResourceLocation 来源_溺水 = 特征("drowning");
    public static final ResourceLocation 来源_外部 = 特征("external_source");
    public static final ResourceLocation 来源_实体 = 特征("entity_source");
    public static final ResourceLocation 来源_环境 = 特征("environment");
    public static final ResourceLocation 来源_投射物实体 = 特征("projectile_entity");
    public static final ResourceLocation 附加_绕过护甲 = 特征("bypasses_armor");
    public static final ResourceLocation 附加_绕过抗性 = 特征("bypasses_resistance");

    public static final ResourceLocation 数值_饥饿值 = 特征("hunger");
    public static final ResourceLocation 数值_最大生命伤害比例 = 特征("max_health_damage_ratio");
    public static final ResourceLocation 标识_当前生物群系 = 特征("current_biome");
    public static final ResourceLocation 数值_当前生物群系停留tick = 特征("current_biome_duration_ticks");
    public static final ResourceLocation 集合_开启技能 = 特征("active_skills");

    public static final String 数据_伤害类型 = "damageType";
    public static final String 数据_直接来源类型 = "directEntityType";
    public static final String 数据_直接来源ID = "directEntityId";
    public static final String 数据_攻击者类型 = "attackerType";
    public static final String 数据_攻击者ID = "attackerId";
    public static final String 数据_事件伤害量 = "eventAmount";

    private 适应事实键() {}

    private static ResourceLocation 特征(String 路径) {
        return ResourceLocation.fromNamespaceAndPath("puellamagi", 路径);
    }
}
