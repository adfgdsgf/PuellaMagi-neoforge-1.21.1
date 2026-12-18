// 文件路径: src/main/java/com/v2t/puellamagi/core/config/通用资源配置.java

package com.v2t.puellamagi.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 基础容量由资源池按系列修正。停止消耗后的恢复延迟对固定和比例两部分同时生效。 */
public class 通用资源配置 {

    public static final ModConfigSpec SPEC;

    // ==================== 魔力值 ====================

    public static final int 最大可配置出力 = 100000;
    public static final ModConfigSpec.DoubleValue 出力上限;
    public static final ModConfigSpec.DoubleValue 魔力值上限;
    public static final ModConfigSpec.DoubleValue 魔力值初始比例;
    public static final ModConfigSpec.DoubleValue 每秒固定回魔;
    public static final ModConfigSpec.DoubleValue 每秒回魔百分比;
    public static final ModConfigSpec.IntValue 魔力值恢复延迟;

    // ==================== 构建配置 ====================

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("resource");
        出力上限 = builder.translation("config.puellamagi.resource.outputLimit")
                .comment("【魔力出力上限】单位时间可同时调用的出力上限。心之种系列每秒耗魔随实际调用量变化。")
                .defineInRange("outputLimit", 160.0, 1.0, (double)最大可配置出力);

        // -------- 魔力值 --------
        builder.push("mana");

        魔力值上限 = builder
                .translation("config.puellamagi.resource.mana.max")
                .comment(
                        "【魔力值上限】玩家的魔力总量。",
                        "这也是各种'按最大魔力值百分比'计算的效果（如力场护盾的耐久）的基准。",
                        "注意：调高本值会同时增强所有'按百分比'的效果，不只是让蓄水池变大。"
                )
                .defineInRange("max", 200.0, 1.0, 100000.0);

        魔力值初始比例 = builder
                .translation("config.puellamagi.resource.mana.initialRatio")
                .comment(
                        "【初始比例】玩家首次获得魔力池时，初始魔力占上限的比例。",
                        "1.0 = 一上线就是满魔；0.0 = 从空开始攒。",
                        "用比例而非绝对值，故上限改动后初始状态仍然合理。"
                )
                .defineInRange("initialRatio", 1.0, 0.0, 1.0);

        每秒固定回魔 = builder.translation("config.puellamagi.resource.mana.regenPerSecond")
                .comment("每秒固定恢复的魔力。与按上限恢复的部分相加，两项都为 0 时关闭自然恢复。")
                .defineInRange("regenPerSecond", 2.0, 0.0, 10000.0);

        每秒回魔百分比 = builder.translation("config.puellamagi.resource.mana.regenPercentPerSecond")
                .comment("每秒额外恢复有效魔力上限的百分之几。1 表示 1%，预留的容量不参与计算。")
                .defineInRange("regenPercentPerSecond", 1.0, 0.0, 100.0);

        魔力值恢复延迟 = builder.translation("config.puellamagi.resource.mana.regenDelayTicks")
                .comment("最后一次消耗后等待多少游戏刻才恢复。20 刻为 1 秒，0 允许边消耗边恢复。")
                .defineInRange("regenDelayTicks", 40, 0, 12000);

        builder.pop();

        builder.pop();

        SPEC = builder.build();
    }

    // ==================== 便捷获取方法 ====================

    /** 魔力值上限。 */
    public static float 获取魔力值上限() {
        return 魔力值上限.get().floatValue();
    }

    /** 魔力值初始比例 0~1。 */
    public static float 获取魔力值初始比例() {
        return 魔力值初始比例.get().floatValue();
    }

    /** 魔力值恢复延迟（tick）。 */
    public static int 获取魔力值恢复延迟() {
        return 魔力值恢复延迟.get();
    }
}
