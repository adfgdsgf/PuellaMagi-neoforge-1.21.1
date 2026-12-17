// 文件路径: src/main/java/com/v2t/puellamagi/core/config/通用资源配置.java

package com.v2t.puellamagi.core.config;

import com.v2t.puellamagi.system.ability.玩家能力;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 通用资源配置（当前承载「魔力值」这一资源类型的数值）
 *
 * <h2>为什么恢复延迟必须可配，且 0 是有意义的合法值</h2>
 * 「停止消耗多久才开始恢复」直接决定持续型技能的手感，两个极端都成立：
 * <ul>
 *     <li><b>延迟 &gt; 0</b>：开着持续技能期间<b>永不恢复</b>，资源条只降不升 →
 *         玩家必须主动收手才能回气，鼓励"开-关-开"的节奏操作。</li>
 *     <li><b>延迟 = 0</b>：恢复与消耗<b>同时生效</b>，净变化 = 恢复速率 − 消耗速率 →
 *         只要消耗低于恢复就能无限开着，资源变成"功率上限"而非"总量池"。</li>
 * </ul>
 * 这是两种完全不同的资源观，不该由代码替玩法作者决定，故做成配置项而非常量。
 *
 * <h2>关于创造模式后门</h2>
 * 项目已有统一入口 {@code 玩家能力.应该跳过限制}（判 isCreative）。这里额外给一个
 * <b>独立开关</b>，是因为"创造模式无限资源"与"创造模式跳过技能CD/蓄力"是两件可分开的事：
 * 调试资源曲线时往往希望创造模式下<b>照常消耗</b>（否则看不出数值是否合理），
 * 但仍想跳过蓄力。故这里可单独关掉资源后门，不影响其他后门。
 *
 * 翻译键格式: config.puellamagi.resource.xxx
 */
public class 通用资源配置 {

    public static final ModConfigSpec SPEC;

    // ==================== 魔力值 ====================

    public static final ModConfigSpec.DoubleValue 出力上限;
    public static final ModConfigSpec.DoubleValue 魔力值上限;
    public static final ModConfigSpec.DoubleValue 魔力值初始比例;
    public static final ModConfigSpec.DoubleValue 魔力值每秒恢复;
    public static final ModConfigSpec.IntValue 魔力值恢复延迟;

    // ==================== 后门 ====================

    public static final ModConfigSpec.BooleanValue 创造模式无限资源;

    // ==================== 构建配置 ====================

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("resource");
        出力上限 = builder.translation("config.puellamagi.resource.outputLimit")
                .comment("【魔力出力上限】可被同时占用的出力总量，与可消耗的魔力储备独立。")
                .defineInRange("outputLimit", 100.0, 1.0, 100000.0);

        // -------- 魔力值 --------
        builder.push("mana");

        魔力值上限 = builder
                .translation("config.puellamagi.resource.mana.max")
                .comment(
                        "【魔力值上限】玩家的魔力总量。",
                        "这也是各种'按最大魔力值百分比'计算的效果（如力场护盾的耐久）的基准。",
                        "注意：调高本值会同时增强所有'按百分比'的效果，不只是让蓄水池变大。"
                )
                .defineInRange("max", 100.0, 1.0, 100000.0);

        魔力值初始比例 = builder
                .translation("config.puellamagi.resource.mana.initialRatio")
                .comment(
                        "【初始比例】玩家首次获得魔力池时，初始魔力占上限的比例。",
                        "1.0 = 一上线就是满魔；0.0 = 从空开始攒。",
                        "用比例而非绝对值，故上限改动后初始状态仍然合理。"
                )
                .defineInRange("initialRatio", 1.0, 0.0, 1.0);

        魔力值每秒恢复 = builder
                .translation("config.puellamagi.resource.mana.regenPerSecond")
                .comment(
                        "【每秒恢复量】魔力自然回流的速度（绝对值，不是百分比）。",
                        "填 0 = 魔力完全不自然恢复，只能靠道具/技能补充。"
                )
                .defineInRange("regenPerSecond", 2.0, 0.0, 10000.0);

        魔力值恢复延迟 = builder
                .translation("config.puellamagi.resource.mana.regenDelayTicks")
                .comment(
                        "【恢复延迟】最后一次消耗魔力后，需要静默多少 tick 才开始恢复（20 tick = 1 秒）。",
                        "",
                        "  填 0   = 一边消耗一边恢复。持续技能的净消耗 = 消耗速率 − 恢复速率，",
                        "          只要消耗低于恢复速率就能无限开着 → 魔力更像'功率上限'。",
                        "  填 >0  = 只要还在消耗就完全不恢复，必须收手静默这么久才回气",
                        "          → 魔力是实打实的'总量池'，鼓励开关节奏操作。",
                        "",
                        "默认 40（2 秒）：脱手两秒后回气，既不惩罚过重也不至于毫无代价。"
                )
                .defineInRange("regenDelayTicks", 40, 0, 12000);

        builder.pop();

        // -------- 后门 --------
        builder.push("cheats");

        创造模式无限资源 = builder
                .translation("config.puellamagi.resource.cheats.creativeInfinite")
                .comment(
                        "【创造模式无限资源】创造模式下资源消耗是否一律视为成功且不实际扣减。",
                        "",
                        "  true （默认）= 创造模式随意释放，不受资源限制，适合搭建与演示。",
                        "  false        = 创造模式下资源照常消耗。调试资源曲线时建议关掉，",
                        "                 否则看不出数值配得合不合理。",
                        "",
                        "注意：本项只管'资源'这一项后门，与技能CD/蓄力的创造模式后门相互独立。"
                )
                .define("creativeInfinite", true);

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

    /** 魔力值每秒恢复量。 */
    public static float 获取魔力值每秒恢复() {
        return 魔力值每秒恢复.get().floatValue();
    }

    /** 魔力值恢复延迟（tick）。 */
    public static int 获取魔力值恢复延迟() {
        return 魔力值恢复延迟.get();
    }

    /** 创造模式是否无限资源。 */
    public static boolean 是否创造模式无限资源() {
        return 创造模式无限资源.get();
    }
}
