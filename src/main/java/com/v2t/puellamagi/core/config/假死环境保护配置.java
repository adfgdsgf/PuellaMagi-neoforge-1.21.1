package com.v2t.puellamagi.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 假死状态环境伤害保护配置。
 *
 * <p>这是一项灵魂宝石领域的临时保护机制，不属于通用适应系统。</p>
 * <p>配置节与翻译键保留旧名称，避免已有服务器配置失效；Java 类型名称已使用实际职责命名。</p>
 */
public final class 假死环境保护配置 {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue 启用;
    public static final ModConfigSpec.IntValue 基础保护时长;
    public static final ModConfigSpec.IntValue 连续判定窗口;
    public static final ModConfigSpec.IntValue 最大保护时长;
    public static final ModConfigSpec.DoubleValue 连续保护倍率;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        // 配置节名称属于已有配置格式，暂不改动。
        builder.push("feignDeathAdaptation");

        启用 = builder
                .translation("config.puellamagi.feignDeathAdaptation.enabled")
                .comment("是否启用假死状态环境伤害保护。",
                        "启用后，假死时持续受到相同类型环境伤害（岩浆、溺水等），",
                        "会对该伤害类型产生临时保护，防止被反复杀死。")
                .define("enabled", true);

        基础保护时长 = builder
                .translation("config.puellamagi.feignDeathAdaptation.baseImmunityDuration")
                .comment("首次触发保护后的基础持续时间（tick）。20tick = 1秒。")
                .defineInRange("baseImmunityDuration", 40, 10, 200);

        连续判定窗口 = builder
                .translation("config.puellamagi.feignDeathAdaptation.consecutiveWindow")
                .comment("连续伤害判定窗口（tick）。",
                        "在此时间内再次受到相同类型环境伤害，保护持续时间会递增。")
                .defineInRange("consecutiveWindow", 600, 100, 2400);

        最大保护时长 = builder
                .translation("config.puellamagi.feignDeathAdaptation.maxImmunityDuration")
                .comment("保护持续时间上限（tick）。")
                .defineInRange("maxImmunityDuration", 200, 40, 1200);

        连续保护倍率 = builder
                .translation("config.puellamagi.feignDeathAdaptation.consecutiveMultiplier")
                .comment("连续触发时的持续时间倍率。")
                .defineInRange("consecutiveMultiplier", 1.5, 1.0, 3.0);

        builder.pop();
        SPEC = builder.build();
    }

    private 假死环境保护配置() {}

    public static boolean 是否启用() {
        return 启用.get();
    }

    public static int 获取基础保护时长() {
        return 基础保护时长.get();
    }

    public static int 获取连续判定窗口() {
        return 连续判定窗口.get();
    }

    public static int 获取最大保护时长() {
        return 最大保护时长.get();
    }

    public static double 获取连续保护倍率() {
        return 连续保护倍率.get();
    }
}
