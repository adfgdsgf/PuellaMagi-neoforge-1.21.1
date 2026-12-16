// 文件路径: src/main/java/com/v2t/puellamagi/core/config/灾厄配置.java

package com.v2t.puellamagi.core.config;

import com.v2t.puellamagi.api.calamity.易损放大范围;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 灾厄之理能力配置
 *
 * <h2>统一的数值模型：一切源于"贴近度"</h2>
 * 灾厄系统里唯一的原始量是<b>贴近度</b>（目标离锚点多近，线性 0~1：贴脸=1、最远边缘=0）。
 * 三个互相独立的效果都各自基于贴近度、各走一条"远端/中点/近端"三点曲线：
 * <ul>
 *     <li><b>强度</b>：贴近度 → 威胁等级。决定灾厄<b>发作频率</b>与<b>抽到哪种灾厄</b>（卡池）。
 *         两端钉死（贴脸=100%、最远=0%），只可调中间点 → {@link #半程威胁度}。</li>
 *     <li><b>动态倍率</b>：贴近度 → 伤害放大倍数。乘进伤害公式，越近打得越疼。
 *         三点可调 → {@link #动态倍率下限}/{@link #动态倍率中点}/{@link #动态倍率上限}。</li>
 *     <li><b>易损涨速</b>：贴近度 → 易损每秒涨多快。三点用"叠满秒数"表达，越近越快 →
 *         {@link #易损叠满秒数_远}/{@link #易损叠满秒数_中}/{@link #易损叠满秒数_近}。</li>
 * </ul>
 * 三者读同一个贴近度、共用同一个三点折线算法，但参数各自独立——调任一条曲线都不牵连其他两条。
 *
 * <h2>完整伤害公式</h2>
 * <pre>最终伤害 = 基础伤害 + 动态倍率 × 技能倍率 × 玩家攻击力 × 易损倍率</pre>
 *
 * 翻译键格式: config.puellamagi.calamity.xxx（支持游戏内配置编辑器，如 Configured mod）。
 */
public class 灾厄配置 {

    public static final ModConfigSpec SPEC;

    // ==================== 强度·范围 ====================

    public static final ModConfigSpec.IntValue 最大生效距离;
    public static final ModConfigSpec.IntValue 半程威胁度;

    // ==================== 伤害·易损 ====================

    public static final ModConfigSpec.DoubleValue 易损上限;
    public static final ModConfigSpec.EnumValue<易损放大范围> 易损放大范围配置;
    // 叠满秒数按"贴近度"三点配置：远(贴近度0,最慢)/中(贴近度0.5)/近(贴近度1贴脸,最快)
    public static final ModConfigSpec.IntValue 易损叠满秒数_远;
    public static final ModConfigSpec.IntValue 易损叠满秒数_中;
    public static final ModConfigSpec.IntValue 易损叠满秒数_近;
    public static final ModConfigSpec.IntValue 易损退完秒数;

    // ==================== 伤害·动态倍率 ====================

    public static final ModConfigSpec.DoubleValue 动态倍率下限;
    public static final ModConfigSpec.DoubleValue 动态倍率中点;
    public static final ModConfigSpec.DoubleValue 动态倍率上限;

    // ==================== 构建配置 ====================

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("calamity");

        // -------- 强度·范围 --------
        builder.push("range");

        最大生效距离 = builder
                .translation("config.puellamagi.calamity.range.maxEffectiveDistance")
                .comment(
                        "灾厄最大生效距离（方块）。被标记者距锚点超出此值则灾厄不发作。",
                        "这是【贴近度】的标尺：距离=0时贴近度=1（贴脸），距离=本值时贴近度=0（最远边缘）。",
                        "越大则压迫范围越广（温水煮青蛙），越小则敌人越容易瞬间贴近导致能力偏弱。"
                )
                .defineInRange("maxEffectiveDistance", 128, 1, 512);

        半程威胁度 = builder
                .translation("config.puellamagi.calamity.range.halfwayThreat")
                .comment(
                        "半程威胁度（百分比）。【强度】= 威胁等级，贴脸恒为100%、最远边缘恒为0%，",
                        "本项定义走到【一半路程】（贴近度0.5）时威胁是满状态的百分之几（只能调这个中间点）。",
                        "强度决定灾厄【发作频率】与【抽到哪种灾厄】，仅影响这两者，不影响伤害/易损。",
                        "调高(如50)：中远距离也算危险，高压区铺得广；调低(如10)：只有贴脸才算狠。",
                        "默认25约等于原平方衰减手感。"
                )
                .defineInRange("halfwayThreat", 25, 0, 100);

        builder.pop();

        // -------- 伤害·易损（随时间累积的脆弱乘区）--------
        builder.push("fragility");

        易损上限 = builder
                .translation("config.puellamagi.calamity.fragility.maxMultiplier")
                .comment(
                        "【易损倍率上限】易损 = 被灾厄缠住的目标【随时间累积】的'脆弱'状态，会让它受到的伤害变高。",
                        "本项是脆弱的最高倍率：例如 3.0 = 最脆时受到的伤害变成 3 倍。1.0 = 关闭易损（不放大）。",
                        "下面三个【叠满秒数】= 从不脆(1.0)一路攒到本上限，需要多少秒。"
                )
                .defineInRange("maxMultiplier", 3.0, 1.0, 100.0);

        易损放大范围配置 = builder
                .translation("config.puellamagi.calamity.fragility.amplifyScope")
                .comment(
                        "【谁打这个变脆的目标，伤害才会被放大】二选一，填下面 Allowed Values 里的中文：",
                        "",
                        "  仅使用者来源 = 只有【标记过它的灾厄使用者本人，以及他的宠物/召唤物】打它，才会更疼。",
                        "              路人、野怪、以及它自己摔落/着火/饥饿等，都【不会】更疼。",
                        "              （注：使用者就算取消了标记，只要这身'脆弱'还没退完，打它仍然更疼。）",
                        "",
                        "  所有伤害   = 任何东西打它都更疼，连它自己摔一跤、被火烧都更疼。（最混乱、最宿命）",
                        "",
                        "推荐【仅使用者来源】：效果聚焦在'被这个灾厄使用者盯上'这件事本身，不波及无关来源。"
                )
                .defineEnum("amplifyScope", 易损放大范围.仅使用者来源);

        易损叠满秒数_远 = builder
                .translation("config.puellamagi.calamity.fragility.fillSecondsFar")
                .comment(
                        "易损叠满秒数·远端（在最远生效边缘，贴近度≈0时）。",
                        "数值越大涨得越慢。这是三档里最慢的一档。"
                )
                .defineInRange("fillSecondsFar", 200, 1, 3600);

        易损叠满秒数_中 = builder
                .translation("config.puellamagi.calamity.fragility.fillSecondsMid")
                .comment(
                        "易损叠满秒数·中点（走到一半路程，贴近度0.5时）。",
                        "三档曲线的中间控制点，调它可改变中距离的累积快慢。"
                )
                .defineInRange("fillSecondsMid", 75, 1, 3600);

        易损叠满秒数_近 = builder
                .translation("config.puellamagi.calamity.fragility.fillSecondsNear")
                .comment(
                        "易损叠满秒数·近端（贴脸，贴近度1时）。",
                        "数值越小涨得越快。这是三档里最快的一档。",
                        "注意：从远走到近全程贴近度一直在涨、易损不清零，所以真贴脸时实际远快于本值。"
                )
                .defineInRange("fillSecondsNear", 5, 1, 3600);

        易损退完秒数 = builder
                .translation("config.puellamagi.calamity.fragility.decaySeconds")
                .comment(
                        "易损退完秒数。目标脱离灾厄（无标记或离开范围）后，易损从满值退回最低1.0要多少秒。",
                        "不是立即归零，而是缓慢消退。与距离无关，是固定的一档退速。"
                )
                .defineInRange("decaySeconds", 100, 1, 3600);

        builder.pop();

        // -------- 伤害·动态倍率（按贴近度放大伤害）--------
        builder.push("dynamicMultiplier");

        动态倍率下限 = builder
                .translation("config.puellamagi.calamity.dynamicMultiplier.min")
                .comment(
                        "动态倍率·远端（在最远生效边缘，贴近度0时）。",
                        "完整公式：最终伤害 = 基础伤害 + 动态倍率 × 技能倍率 × 玩家攻击力 × 易损倍率。",
                        "1.0 表示远处不额外放大伤害。"
                )
                .defineInRange("min", 1.0, 0.0, 100.0);

        动态倍率中点 = builder
                .translation("config.puellamagi.calamity.dynamicMultiplier.mid")
                .comment(
                        "动态倍率·中点（走到一半路程，贴近度0.5时）。",
                        "三点曲线的中间控制点，调它可改变中距离的伤害放大程度。"
                )
                .defineInRange("mid", 1.5, 0.0, 100.0);

        动态倍率上限 = builder
                .translation("config.puellamagi.calamity.dynamicMultiplier.max")
                .comment(
                        "动态倍率·近端（贴脸，贴近度1时）。",
                        "越大则越近时灾厄伤害放大越狠，形成瞬间致命感。"
                )
                .defineInRange("max", 3.0, 0.0, 100.0);

        builder.pop();

        builder.pop();

        SPEC = builder.build();
    }

    // ==================== 便捷获取方法 ====================

    // ---- 强度·范围 ----

    /** 灾厄最大生效距离（方块），即贴近度标尺 */
    public static int 获取最大生效距离() {
        return 最大生效距离.get();
    }

    /** 半程威胁度（百分比，0~100）。贴近度0.5处的强度 */
    public static int 获取半程威胁度() {
        return 半程威胁度.get();
    }

    // ---- 易损 ----

    /** 易损倍率上限 */
    public static float 获取易损上限() {
        return 易损上限.get().floatValue();
    }

    /** 易损放大范围（仅使用者来源 / 所有伤害） */
    public static 易损放大范围 获取易损放大范围() {
        return 易损放大范围配置.get();
    }

    /** 易损叠满秒数·远端（贴近度≈0，最慢） */
    public static int 获取易损叠满秒数_远() {
        return 易损叠满秒数_远.get();
    }

    /** 易损叠满秒数·中点（贴近度0.5） */
    public static int 获取易损叠满秒数_中() {
        return 易损叠满秒数_中.get();
    }

    /** 易损叠满秒数·近端（贴近度1贴脸，最快） */
    public static int 获取易损叠满秒数_近() {
        return 易损叠满秒数_近.get();
    }

    /** 易损退完秒数（脱离灾厄后退回最低1.0要多少秒） */
    public static int 获取易损退完秒数() {
        return 易损退完秒数.get();
    }

    // ---- 动态倍率 ----

    /** 动态倍率·远端（贴近度0时） */
    public static double 获取动态倍率下限() {
        return 动态倍率下限.get();
    }

    /** 动态倍率·中点（贴近度0.5时） */
    public static double 获取动态倍率中点() {
        return 动态倍率中点.get();
    }

    /** 动态倍率·近端（贴近度1贴脸时） */
    public static double 获取动态倍率上限() {
        return 动态倍率上限.get();
    }
}
