// 文件路径: src/main/java/com/v2t/puellamagi/core/config/通用配置.java

package com.v2t.puellamagi.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 通用配置（跨能力的全局规则）
 *
 * 存放不属于任何单一能力、而是影响全模组的全局开关。
 * 与 {@link 时停配置} 等"单能力配置"并列，由 {@link ModConfig} 统一注册。
 *
 * 翻译键格式: config.puellamagi.general.xxx
 * 用于支持游戏内配置编辑器（如 Configured mod）。
 *
 * 当前内容：
 * - 破坏方块全局总闸：服主一键管控"任何能力能否破坏世界方块"。
 *   这是"全局总闸 AND 能力自身开关"两层模型的上层闸门，
 *   具体判定见 {@link com.v2t.puellamagi.foundation.world.方块破坏工具#是否允许破坏(boolean)}。
 */
public class 通用配置 {

    public static final ModConfigSpec SPEC;

    // ==================== 破坏方块全局总闸 ====================

    public static final ModConfigSpec.BooleanValue 允许破坏方块;

    public static final ModConfigSpec.DoubleValue 潜行抓地倍率;
    public static final ModConfigSpec.DoubleValue 安全碰撞速度, 单位冲击伤害, 方块吸能系数, 单位硬度破坏功;
    public static final ModConfigSpec.IntValue 损伤保留刻数, 惯性保留刻数;

    // ==================== 构建配置 ====================

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("general");

        // 破坏方块相关
        builder.push("worldDamage");

        允许破坏方块 = builder
                .translation("config.puellamagi.general.worldDamage.allowBlockDestruction")
                .comment(
                        "【全局总闸】是否允许任何能力破坏世界方块。",
                        "关闭后，所有能力都不会破坏方块（无视各能力自身的破坏开关），用于服主统一防熊。",
                        "开启后，还需要对应能力自身的破坏开关也开启，才会真正破坏方块。"
                )
                .define("allowBlockDestruction", true);

        builder.pop();

        builder.push("support");
        潜行抓地倍率 = builder.comment("潜行借力时，地面对水平外力的抵抗倍率。零为关闭。").defineInRange("crouchGrip", 4.0, 0, 30);
        builder.pop();
        builder.push("impact");
        安全碰撞速度 = builder.comment("外力造成的法向速度低于此值时无碰撞伤害（格/刻）").defineInRange("safeSpeed", .3, 0, 4);
        单位冲击伤害 = builder.comment("生物每吸收一单位冲击能量造成的生命值伤害").defineInRange("damageScale", 24.0, 0, 100);
        方块吸能系数 = builder.comment("生物和方块各吸收一半能量时对应的方块硬度").defineInRange("halfHardness", 1.0, .01, 100);
        单位硬度破坏功 = builder.comment("方块每单位硬度可吸收的能量").defineInRange("fractureEnergy", .35, .01, 100);
        损伤保留刻数 = builder.comment("上次撞击后保留方块损伤的游戏刻数").defineInRange("crackTicks", 80, 1, 400);
        惯性保留刻数 = builder.comment("松开后最多跟踪外力贡献的游戏刻数").defineInRange("inertiaTicks", 12, 1, 100);
        builder.pop();
        builder.pop();

        SPEC = builder.build();
    }

    // ==================== 便捷获取方法 ====================

    /** 全局总闸：是否允许任何能力破坏方块 */
    public static boolean 是否允许破坏方块() {
        return 允许破坏方块.get();
    }
}
