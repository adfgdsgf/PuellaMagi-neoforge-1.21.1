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
 *   具体判定见 {@link com.v2t.puellamagi.util.方块破坏工具#是否允许破坏(boolean)}。
 */
public class 通用配置 {

    public static final ModConfigSpec SPEC;

    // ==================== 破坏方块全局总闸 ====================

    public static final ModConfigSpec.BooleanValue 允许破坏方块;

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

        builder.pop();

        SPEC = builder.build();
    }

    // ==================== 便捷获取方法 ====================

    /** 全局总闸：是否允许任何能力破坏方块 */
    public static boolean 是否允许破坏方块() {
        return 允许破坏方块.get();
    }
}
