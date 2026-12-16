// 文件路径: src/main/java/com/v2t/puellamagi/core/config/calamity/落雷配置.java

package com.v2t.puellamagi.core.config.calamity;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 落雷灾厄·专属配置
 *
 * <h2>归属</h2>
 * 与 {@link 天降铁砧配置} 同属 {@code config.calamity} 子包：一个灾厄事件一个配置类、一个独立 toml。
 * 改落雷手感只看 puellamagi/灾厄_落雷.toml，互不干扰，符合高内聚。
 *
 * <h2>设计</h2>
 * 落雷属"凭空生成型"灾厄：在目标位置召唤一道<b>纯表演</b>闪电（视觉+音效，不自带原版伤害/引燃），
 * 伤害统一走灾厄公式，引燃时长本配置单列。情境要求"目标头顶露天"（室内被雷劈不合理）。
 *
 * 翻译键格式: config.puellamagi.calamity.lightning.xxx
 */
public class 落雷配置 {

    public static final ModConfigSpec SPEC;

    // ==================== 行为 ====================

    public static final ModConfigSpec.IntValue 引燃秒数;
    public static final ModConfigSpec.BooleanValue 需要露天;

    // ==================== 触发与抽取 ====================

    public static final ModConfigSpec.DoubleValue 最低触发强度;
    public static final ModConfigSpec.BooleanValue 启用;

    // ==================== 伤害 ====================

    public static final ModConfigSpec.DoubleValue 基础伤害;
    public static final ModConfigSpec.DoubleValue 技能倍率;

    // ==================== 构建配置 ====================

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("lightning");

        // -------- 行为 --------
        builder.push("behavior");

        引燃秒数 = builder
                .translation("config.puellamagi.calamity.lightning.fireSeconds")
                .comment(
                        "落雷命中后点燃目标的秒数（闪电本身用纯表演模式不自带引燃，故在此单列）。",
                        "设为 0 则只劈不烧。"
                )
                .defineInRange("fireSeconds", 3, 0, 60);

        需要露天 = builder
                .translation("config.puellamagi.calamity.lightning.requireSky")
                .comment(
                        "是否要求目标头顶露天才可落雷（更符合现实、避免室内被雷劈的违和）。",
                        "开启：仅当目标能看见天空时本灾厄才参与抽取；关闭：任意位置都可能落雷。"
                )
                .define("requireSky", true);

        builder.pop();

        // -------- 触发与抽取 --------
        builder.push("trigger");

        最低触发强度 = builder
                .translation("config.puellamagi.calamity.lightning.minStrength")
                .comment(
                        "最低触发强度（0~1）。当前强度低于此值时本灾厄不参与抽取。",
                        "落雷属中等威胁，门槛默认中等。"
                )
                .defineInRange("minStrength", 0.45, 0.0, 1.0);

        启用 = builder
                .translation("config.puellamagi.calamity.lightning.enabled")
                .comment(
                        "是否启用本灾厄。关闭则永不参与抽取、永不发作。",
                        "（洗牌袋抽卡下每个灾厄迟早都会轮到，故用开关取代旧的权重数值）"
                )
                .define("enabled", true);

        builder.pop();

        // -------- 伤害 --------
        builder.push("damage");

        基础伤害 = builder
                .translation("config.puellamagi.calamity.lightning.baseDamage")
                .comment(
                        "基础伤害：落雷本身的固定伤害量级（与攻击力无关的保底部分）。",
                        "默认 5.0 = 原版闪电对实体的伤害值，保证手感与原版被雷劈一致。",
                        "（本灾厄用纯表演闪电屏蔽了原版伤害，改由本项一刀算清，避免原版随机引燃/劈火等副作用）",
                        "完整公式：最终伤害 = 基础伤害 + 动态倍率 × 技能倍率 × 玩家攻击力 × 易损倍率。"
                )
                .defineInRange("baseDamage", 5.0, 0.0, 1000.0);

        技能倍率 = builder
                .translation("config.puellamagi.calamity.lightning.skillMultiplier")
                .comment(
                        "技能倍率：把玩家攻击力换算进伤害的固有系数（落雷本身的强度）。",
                        "动态倍率会乘在它上面放大（贴脸时整体最高放大到动态倍率上限倍）。"
                )
                .defineInRange("skillMultiplier", 1.0, 0.0, 100.0);

        builder.pop();

        builder.pop();

        SPEC = builder.build();
    }

    // ==================== 便捷获取方法 ====================

    // ---- 行为 ----

    /** 落雷命中后点燃目标的秒数 */
    public static int 获取引燃秒数() {
        return 引燃秒数.get();
    }

    /** 是否要求目标头顶露天才可落雷 */
    public static boolean 是否需要露天() {
        return 需要露天.get();
    }

    // ---- 触发与抽取 ----

    /** 最低触发强度（0~1） */
    public static float 获取最低触发强度() {
        return 最低触发强度.get().floatValue();
    }

    /** 是否启用本灾厄 */
    public static boolean 是否启用() {
        return 启用.get();
    }

    // ---- 伤害 ----

    /** 基础伤害 */
    public static float 获取基础伤害() {
        return 基础伤害.get().floatValue();
    }

    /** 技能倍率 */
    public static float 获取技能倍率() {
        return 技能倍率.get().floatValue();
    }
}
