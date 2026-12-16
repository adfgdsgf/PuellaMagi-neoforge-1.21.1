package com.v2t.puellamagi.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 通用适应系统的服务端配置。 */
public final class 适应配置 {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue 衰减间隔秒;
    public static final ModConfigSpec.DoubleValue 基础衰减比例;
    public static final ModConfigSpec.DoubleValue 每级衰减倍率;
    public static final ModConfigSpec.IntValue 一级适应时长秒;
    public static final ModConfigSpec.IntValue 每级增加适应时长秒;
    public static final ModConfigSpec.IntValue 通用目标时长秒;
    public static final ModConfigSpec.IntValue 生命恢复间隔tick;
    public static final ModConfigSpec.IntValue 生命恢复最低间隔tick;
    public static final ModConfigSpec.DoubleValue 每次适应强化百分比;
    public static final ModConfigSpec.DoubleValue 生命恢复最大倍率;
    public static final ModConfigSpec.IntValue 临界保护持续tick;
    public static final ModConfigSpec.IntValue 黑暗亮度上限;

    private static final int 默认一级适应时长秒 = 15;
    private static final int 默认每级增加适应时长秒 = 5;
    private static final int 默认通用目标时长秒 = 10;
    private static final int 默认生命恢复间隔tick = 20;
    private static final int 默认生命恢复最低间隔tick = 7;
    private static final double 默认每次适应强化百分比 = 0.10D;
    private static final double 默认生命恢复最大倍率 = 2.0D;
    private static final int 默认临界保护持续tick = 5;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("adaptation");

        衰减间隔秒 = builder.comment("未变身时，一个衰减周期的在线秒数。进度在周期内持续减少。")
                .defineInRange("decayIntervalSeconds", 10, 1, Integer.MAX_VALUE);
        基础衰减比例 = builder.comment("一级现象每周期扣除的理论满轮比例。0.01 为 1%，0 关闭衰减。")
                .defineInRange("decayFraction", 0.01D, 0.0D, 1.0D);
        每级衰减倍率 = builder.comment("每高一级，衰减量乘以此倍率。")
                .defineInRange("decayMultiplierPerLevel", 1.5D, 1.0D, 100.0D);
        一级适应时长秒 = builder.comment("等级1现象完成一轮适应所需的秒数。")
                .defineInRange("levelOneAdaptationDurationSeconds", 默认一级适应时长秒, 15, Integer.MAX_VALUE);
        每级增加适应时长秒 = builder.comment("现象等级每增加一级，适应时长增加的秒数。")
                .defineInRange("adaptationDurationSecondsPerLevel", 默认每级增加适应时长秒, 5, Integer.MAX_VALUE);
        通用目标时长秒 = builder.comment("通用目标完成一轮强化所需的秒数。")
                .defineInRange("universalGoalDurationSeconds", 默认通用目标时长秒, 1, Integer.MAX_VALUE);
        生命恢复间隔tick = builder.comment("生命恢复适应未强化时的基础执行间隔，不能低于1tick。")
                .defineInRange("recoveryIntervalTicks", 默认生命恢复间隔tick, 20, Integer.MAX_VALUE);
        生命恢复最低间隔tick = builder.comment("生命恢复适应满级时的执行间隔，不能低于1tick。")
                .defineInRange("minimumRecoveryIntervalTicks", 默认生命恢复最低间隔tick, 7, Integer.MAX_VALUE);
        每次适应强化百分比 = builder.comment("所有适应路线每完成一轮增加的进度，0.10表示10个百分点。")
                .defineInRange("adaptationEnhancementPercent", 默认每次适应强化百分比, 0.000001D, 1.0D);
        生命恢复最大倍率 = builder.comment("单个现象生命恢复相对该现象最高DPS的最大倍率。")
                .defineInRange("maximumRecoveryMultiplier", 默认生命恢复最大倍率, 0.0D, Double.MAX_VALUE);
        临界保护持续tick = builder.comment("临界保护状态持续的tick数，期间阻止死亡。")
                .defineInRange("criticalProtectionDurationTicks", 默认临界保护持续tick, 5, Integer.MAX_VALUE);

        黑暗亮度上限 = builder.comment("玩家眼部环境亮度不高于此值时触发黑暗适应。")
                .defineInRange("darknessLightThreshold", 7, 0, 14);

        builder.pop();
        SPEC = builder.build();
    }

    private 适应配置() {}

    public static long 获取适应时长tick(int 现象等级) {
        if (现象等级 == 0) return 获取通用目标时长tick();
        try {
            return com.v2t.puellamagi.system.adaptation.适应时长规则.按现象等级计算tick(
                    现象等级, 一级适应时长秒.get(), 每级增加适应时长秒.get());
        } catch (IllegalStateException 未加载) {
            return com.v2t.puellamagi.system.adaptation.适应时长规则.按现象等级计算tick(
                    现象等级, 默认一级适应时长秒, 默认每级增加适应时长秒);
        }
    }

    private static <T> T 取值(ModConfigSpec.ConfigValue<T> 字段) {
        try {
            return 字段.get();
        } catch (IllegalStateException 未加载) {
            return 字段.getDefault();
        }
    }

    public static long 获取衰减间隔tick() { return 取值(衰减间隔秒) * 20L; }
    public static double 获取基础衰减比例() { return 取值(基础衰减比例); }
    public static double 获取每级衰减倍率() { return 取值(每级衰减倍率); }

    public static long 获取通用目标时长tick() {
        try {
            return 通用目标时长秒.get() * 20L;
        } catch (IllegalStateException 未加载) {
            return 默认通用目标时长秒 * 20L;
        }
    }

    public static long 获取生命恢复间隔tick() {
        try {
            return Math.max(1L, 生命恢复间隔tick.get());
        } catch (IllegalStateException 未加载) {
            return 默认生命恢复间隔tick;
        }
    }

    public static long 获取生命恢复最低间隔tick() {
        try {
            return Math.max(1L, 生命恢复最低间隔tick.get());
        } catch (IllegalStateException 未加载) {
            return 默认生命恢复最低间隔tick;
        }
    }

    public static double 获取每次适应强化百分比() {
        try {
            return 每次适应强化百分比.get();
        } catch (IllegalStateException 未加载) {
            return 默认每次适应强化百分比;
        }
    }

    public static double 获取生命恢复最大倍率() {
        try {
            return 生命恢复最大倍率.get();
        } catch (IllegalStateException 未加载) {
            return 默认生命恢复最大倍率;
        }
    }

    public static long 获取临界保护持续tick() {
        try {
            return Math.max(1L, 临界保护持续tick.get());
        } catch (IllegalStateException 未加载) {
            return 默认临界保护持续tick;
        }
    }
}
