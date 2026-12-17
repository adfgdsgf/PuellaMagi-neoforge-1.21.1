package com.v2t.puellamagi.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class 斩击配置 {
    private 斩击配置() {}
    private static final ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue 破坏方块 = builder.comment("斩击切开方块，不掉落。仍受全局开关和保护事件约束。").translation("config.puellamagi.slash.cutBlocks").define("cutBlocks", true);
    public static final ModConfigSpec.DoubleValue 射程 = builder.translation("config.puellamagi.slash.reach").defineInRange("reach", 64.0, 1, 128);
    public static final ModConfigSpec.DoubleValue 速度 = builder.translation("config.puellamagi.slash.speed").defineInRange("speed", 2.0, .1, 8);
    public static final ModConfigSpec.DoubleValue 伤害倍率 = builder.translation("config.puellamagi.slash.damageFactor").defineInRange("damageFactor", 1.5, 0, 100);
    public static final ModConfigSpec.DoubleValue 最大划幅 = builder.comment("楔形最大开角（度）").translation("config.puellamagi.slash.maxAngle").defineInRange("maxAngle", 90.0, 5, 120);
    public static final ModConfigSpec.DoubleValue 半厚 = builder.translation("config.puellamagi.slash.halfThickness").defineInRange("halfThickness", .5, .05, 1);
    public static final ModConfigSpec.DoubleValue 半深 = builder.translation("config.puellamagi.slash.halfDepth").defineInRange("halfDepth", .5, .1, 1);
    public static final ModConfigSpec SPEC = builder.build();
}
