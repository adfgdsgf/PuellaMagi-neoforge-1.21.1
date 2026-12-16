// 文件路径: src/main/java/com/v2t/puellamagi/core/config/calamity/天降铁砧配置.java

package com.v2t.puellamagi.core.config.calamity;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 天降铁砧灾厄·专属配置
 *
 * <h2>为什么单独成包成文件</h2>
 * 灾厄事件会越来越多（操作失误流、交互背叛流……）。若把每个事件的参数都塞进
 * {@link com.v2t.puellamagi.core.config.灾厄配置}，它会越来越臃肿。故按"作用域"切：
 * <ul>
 *     <li><b>灾厄全局</b>（最大生效距离、半程威胁度、易损、动态倍率）→ 留在 灾厄配置</li>
 *     <li><b>单个灾厄事件自己的参数</b>（铁砧的生成高度、坠落伤害参数……）→ 各自一个配置类</li>
 * </ul>
 * 本包 {@code config.calamity} 专放"每个灾厄事件自己的"配置，一个事件一个类、一个独立 toml 文件。
 * 改铁砧手感只看这一个文件，互不干扰，符合高内聚。
 *
 * <h2>基础伤害 = 动态坠落伤害（拟真）</h2>
 * 铁砧不再用固定基础伤害，而是<b>命中瞬间按真实飞行距离</b>复刻原版坠落物公式动态计算
 * （见 {@code 原版坠落伤害工具}）：掉得越高砸得越疼、封顶。每格伤害/上限在此可配，
 * 默认对齐原版铁砧（每格 2.0、上限 40）。
 *
 * <h2>生成高度随贴近度（越近生成越高 → 掉得越久越狠）</h2>
 * 生成高度不再是单值，而是按<b>贴近度</b>在 [下限, 上限] 间插值：越贴脸（贴近度越高）铁砧生成越高，
 * 配合上面的动态坠落伤害，自然形成"越近越致命"。
 *
 * 翻译键格式: config.puellamagi.calamity.fallingAnvil.xxx
 */
public class 天降铁砧配置 {

    public static final ModConfigSpec SPEC;

    // ==================== 行为参数 ====================

    /** 生成高度下限（贴近度=0 时，目标头顶上方多少格生成） */
    public static final ModConfigSpec.IntValue 生成高度下限;
    /** 生成高度上限（贴近度=1 时，目标头顶上方多少格生成） */
    public static final ModConfigSpec.IntValue 生成高度上限;
    public static final ModConfigSpec.DoubleValue 下落强度加成;
    public static final ModConfigSpec.IntValue 绝对下落上限;
    public static final ModConfigSpec.BooleanValue 破坏方块;

    // ==================== 触发与抽取 ====================

    public static final ModConfigSpec.DoubleValue 最低触发强度;
    public static final ModConfigSpec.BooleanValue 启用;

    // ==================== 坠落伤害（动态基础伤害） ====================

    /** 每有效下落格造成的基础伤害（原版铁砧 = 2.0） */
    public static final ModConfigSpec.DoubleValue 每格伤害;
    /** 坠落基础伤害上限（原版铁砧 = 40） */
    public static final ModConfigSpec.DoubleValue 坠落伤害上限;
    /** 技能倍率（魔法附加部分：把玩家攻击力换算进伤害的系数） */
    public static final ModConfigSpec.DoubleValue 技能倍率;

    // ==================== 构建配置 ====================

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("fallingAnvil");

        // -------- 行为 --------
        builder.push("behavior");

        生成高度下限 = builder
                .translation("config.puellamagi.calamity.fallingAnvil.spawnHeightMin")
                .comment(
                        "生成高度下限：贴近度=0（最远生效处）时，铁砧在目标头顶上方多少格生成。",
                        "生成越低越突然、下落越短伤害越低。"
                )
                .defineInRange("spawnHeightMin", 6, 1, 256);

        生成高度上限 = builder
                .translation("config.puellamagi.calamity.fallingAnvil.spawnHeightMax")
                .comment(
                        "生成高度上限：贴近度=1（贴脸）时，铁砧在目标头顶上方多少格生成。",
                        "实际生成高度按贴近度在[下限,上限]间线性插值——越贴脸生成越高、掉得越久、砸得越狠。",
                        "应大于等于下限，且建议小于绝对下落上限。"
                )
                .defineInRange("spawnHeightMax", 20, 1, 256);

        下落强度加成 = builder
                .translation("config.puellamagi.calamity.fallingAnvil.fallStrengthBonus")
                .comment(
                        "下落速度的强度加成（方块/tick）。强度=0时不给初速、按原版重力自然下落；",
                        "强度>0时额外叠加 强度×此值 的向下初速，越近掉得越快、越难躲。",
                        "（强度由贴近度经威胁曲线得出，见灾厄配置 halfwayThreat）"
                )
                .defineInRange("fallStrengthBonus", 2.0, 0.0, 20.0);

        绝对下落上限 = builder
                .translation("config.puellamagi.calamity.fallingAnvil.maxFallDistance")
                .comment(
                        "铁砧的绝对下落距离上限（方块）。超过此距离仍未落地则强制消失。",
                        "纯物理兜底，防止铁砧穿墙掉进虚空无限下落。建议大于生成高度上限。"
                )
                .defineInRange("maxFallDistance", 32, 8, 512);

        破坏方块 = builder
                .translation("config.puellamagi.calamity.fallingAnvil.destroyBlocks")
                .comment(
                        "铁砧穿墙时是否破坏沿途方块、落地是否炸出碗状坑。",
                        "关闭：纯穿墙，不破坏任何方块（幽灵般穿过）。",
                        "开启：穿墙破坏沿途、落地炸碗状坑（需全局总闸 allowBlockDestruction 也开启才生效）。"
                )
                .define("destroyBlocks", false);

        builder.pop();

        // -------- 触发与抽取 --------
        builder.push("trigger");

        最低触发强度 = builder
                .translation("config.puellamagi.calamity.fallingAnvil.minStrength")
                .comment(
                        "最低触发强度（0~1）。当前强度低于此值时本灾厄不参与抽取。",
                        "越高则越贴脸才会天降铁砧；越低则较远也可能触发。"
                )
                .defineInRange("minStrength", 0.65, 0.0, 1.0);

        启用 = builder
                .translation("config.puellamagi.calamity.fallingAnvil.enabled")
                .comment(
                        "是否启用本灾厄。关闭则永不参与抽取、永不发作。",
                        "（洗牌袋抽卡下每个灾厄迟早都会轮到，故用开关取代旧的权重数值）"
                )
                .define("enabled", true);

        builder.pop();

        // -------- 坠落伤害（动态基础伤害） --------
        builder.push("damage");

        每格伤害 = builder
                .translation("config.puellamagi.calamity.fallingAnvil.damagePerBlock")
                .comment(
                        "每有效下落格造成的基础伤害。基础伤害 = min( floor( (实际下落格数-1) × 此值 ), 上限 )。",
                        "命中瞬间按铁砧真实飞行距离计算（掉得越高越疼），复刻原版坠落物手感。",
                        "默认 2.0 = 原版铁砧每格伤害。"
                )
                .defineInRange("damagePerBlock", 2.0, 0.0, 100.0);

        坠落伤害上限 = builder
                .translation("config.puellamagi.calamity.fallingAnvil.maxFallDamage")
                .comment(
                        "坠落基础伤害的封顶值。无论掉多高，基础伤害不超过此值。",
                        "默认 40 = 原版坠落物砸击伤害上限。"
                )
                .defineInRange("maxFallDamage", 40.0, 0.0, 1000.0);

        技能倍率 = builder
                .translation("config.puellamagi.calamity.fallingAnvil.skillMultiplier")
                .comment(
                        "技能倍率：把玩家攻击力换算进伤害的固有系数（魔法附加部分）。",
                        "完整公式：最终伤害 = 坠落基础伤害(动态) + 动态倍率 × 技能倍率 × 玩家攻击力 × 易损倍率。",
                        "动态倍率会乘在它上面放大（贴脸时整体最高放大到动态倍率上限倍）。"
                )
                .defineInRange("skillMultiplier", 3.0, 0.0, 100.0);

        builder.pop();

        builder.pop();

        SPEC = builder.build();
    }

    // ==================== 便捷获取方法 ====================

    // ---- 行为 ----

    /** 生成高度下限（贴近度=0 时的头顶上方格数） */
    public static int 获取生成高度下限() {
        return 生成高度下限.get();
    }

    /** 生成高度上限（贴近度=1 时的头顶上方格数） */
    public static int 获取生成高度上限() {
        return 生成高度上限.get();
    }

    /** 下落速度的强度加成（方块/tick） */
    public static double 获取下落强度加成() {
        return 下落强度加成.get();
    }

    /** 绝对下落上限（方块，物理兜底） */
    public static int 获取绝对下落上限() {
        return 绝对下落上限.get();
    }

    /** 铁砧自身的破坏方块开关（最终是否破坏还需全局总闸，见 方块破坏工具） */
    public static boolean 是否破坏方块() {
        return 破坏方块.get();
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

    // ---- 坠落伤害 ----

    /** 每有效下落格的基础伤害 */
    public static double 获取每格伤害() {
        return 每格伤害.get();
    }

    /** 坠落基础伤害上限 */
    public static double 获取坠落伤害上限() {
        return 坠落伤害上限.get();
    }

    /** 技能倍率（魔法附加部分） */
    public static float 获取技能倍率() {
        return 技能倍率.get().floatValue();
    }
}
