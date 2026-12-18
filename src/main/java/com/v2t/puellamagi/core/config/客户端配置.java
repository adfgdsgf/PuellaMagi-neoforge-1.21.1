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

    public static final ModConfigSpec.BooleanValue 画板环视;
    public static final ModConfigSpec.DoubleValue 画板转速;
    public static final double 画板最高倍率 = 2;

    public static final ModConfigSpec.BooleanValue 启用拖动;
    public enum 手势视角 { PRECISION, FREE_LOOK, HAND_SWING, PULL_BACK }
    public static final ModConfigSpec.EnumValue<手势视角> 划动镜头, 甩动镜头;
    public enum 操纵响应 {
        NATURAL(0), RESPONSIVE(.5), IMMEDIATE(1);
        public final double 比例;
        操纵响应(double ratio) { 比例 = ratio; }
    }
    public static final ModConfigSpec.EnumValue<操纵响应> 操线响应;
    public static final ModConfigSpec.DoubleValue 手势镜头跟随;
    public static final ModConfigSpec.DoubleValue 拖动起步角, 拖动满速, 划动静止速度, 划动停顿;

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

        builder.push("gesture");
        划动镜头 = builder.comment("精瞄在短划时轻跟，接近画面边缘时加快转向。跟手全速转向。")
                .defineEnum("strokeCamera",手势视角.PRECISION,手势视角.PRECISION,手势视角.HAND_SWING);
        甩动镜头 = builder.comment("自由保留原有手势转向比例，跟手按鼠标转向施力，拉远临时扩大取景")
                .defineEnum("swingCamera",手势视角.FREE_LOOK,手势视角.FREE_LOOK,手势视角.HAND_SWING,手势视角.PULL_BACK);
        操线响应 = builder.comment("自然保留线长和惯性带来的延迟，即时让手势当刻传到线头。实际受力仍受线材和碰撞约束")
                .defineEnum("swingResponse", 操纵响应.NATURAL);
        手势镜头跟随 = builder.comment("自由或拉远模式下的鼠标转向比例。0 忽略，1 完整转向").defineInRange("cameraFollow",0.0,0,1);
        启用拖动 = builder.comment("允许正在操纵目标的技能读取修饰键下的鼠标划动速度").define("drag", true);
        拖动起步角 = builder.comment("每游戏刻过滤的微小转角（度）").defineInRange("deadZone", 1.5, 0, 15);
        拖动满速 = builder.comment("达到满速的角速度（度/秒）").defineInRange("fullSpeed", 180.0, 10, 1080);
        划动静止速度 = builder.comment("低于此角速度视为停笔（度/秒）").defineInRange("idleSpeed", 6.0, 0, 100);
        划动停顿 = builder.comment("一笔结束前的停顿时间（秒）").defineInRange("pause", .08, .02, .5);
        builder.pop();
        builder.push("wrapBoard");
        画板环视 = builder.comment("打开画板时使用循环视图，关闭时使用单人偶").define("panorama",false);
        画板转速 = builder.comment("画线到达边缘时的自动转速倍率，0 为关闭，1 为默认")
                .defineInRange("edgeSpeed",1.0,0,画板最高倍率);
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
