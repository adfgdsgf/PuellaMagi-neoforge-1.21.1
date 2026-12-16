// 文件路径: src/main/java/com/v2t/puellamagi/core/config/客户端配置.java

package com.v2t.puellamagi.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 客户端配置（仅本机生效、不参与网络同步）
 *
 * <h2>放什么</h2>
 * 纯客户端的视觉/手感偏好——只影响"我自己屏幕上看到的样子"，不影响服务端逻辑、不影响他人。
 * 这类项放 CLIENT 配置最轻：无需同步、无需 Capability，玩家各自配各自的。
 *
 * <h2>与"个人设置"的分工</h2>
 * 个人设置（{@link com.v2t.puellamagi.api.settings.玩家设置项}）是"是否启用某行为"的开关，
 * 多为布尔、可能被服务端逻辑读取（如友伤/觉醒），故走 Capability + 同步。
 * 本配置放"连续数值型纯客户端表现"（如颜色 RGB），开关组件表达不了、也无需服务端知道。
 *
 * 翻译键格式: config.puellamagi.client.xxx
 */
public class 客户端配置 {

    public static final ModConfigSpec SPEC;

    // ==================== 准星发光 ====================

    /** 准星发光轮廓颜色的 R/G/B 分量（0~255）。开关在个人设置面板，颜色在此。 */
    public static final ModConfigSpec.IntValue 准星发光颜色R;
    public static final ModConfigSpec.IntValue 准星发光颜色G;
    public static final ModConfigSpec.IntValue 准星发光颜色B;

    // ==================== 构建配置 ====================

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("crosshairGlow");

        准星发光颜色R = builder
                .translation("config.puellamagi.client.crosshairGlow.colorR")
                .comment("准星发光轮廓颜色·红色分量（0~255）。默认暗红主题。")
                .defineInRange("colorR", 200, 0, 255);

        准星发光颜色G = builder
                .translation("config.puellamagi.client.crosshairGlow.colorG")
                .comment("准星发光轮廓颜色·绿色分量（0~255）。")
                .defineInRange("colorG", 40, 0, 255);

        准星发光颜色B = builder
                .translation("config.puellamagi.client.crosshairGlow.colorB")
                .comment("准星发光轮廓颜色·蓝色分量（0~255）。")
                .defineInRange("colorB", 40, 0, 255);

        builder.pop();

        SPEC = builder.build();
    }

    // ==================== 便捷获取方法 ====================

    /**
     * 准星发光轮廓颜色，打包成 0xRRGGBB 的整数（供渲染管线使用）
     */
    public static int 获取准星发光颜色() {
        int r = 准星发光颜色R.get();
        int g = 准星发光颜色G.get();
        int b = 准星发光颜色B.get();
        return (r << 16) | (g << 8) | b;
    }
}
