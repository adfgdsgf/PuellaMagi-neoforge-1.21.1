// 文件路径: src/main/java/com/v2t/puellamagi/core/config/力场护盾配置.java

package com.v2t.puellamagi.core.config;

import com.v2t.puellamagi.system.ability.barrier.护盾巢体几何;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 力场护盾配置
 *
 * <h2>数值模型：只有一条耐久线</h2>
 * 护盾的强弱是<b>单一标量</b>：耐久 1.0 = 完好，0 = 崩解失效。受击即消耗，脱战即回复。
 * "过热"与"崩坏"不是两个量，而是这一条线的两个阶段：
 * <ul>
 *     <li><b>过热</b>= 耐久损耗的<b>过程</b>。损耗越深，盾越显形、越偏橙红，
 *         这是玩家判断"还能不能再吃一发"的读数（护盾没有血条 HUD，一切靠看）。</li>
 *     <li><b>崩坏</b>= 耐久耗尽的<b>结果</b>。整面盾从最后那一击的落点开始逐格瓦解，
 *         同时失效并进入冷却。它是纯视觉表现，不占任何状态。</li>
 * </ul>
 *
 * <p>本项目曾把两者做成各自独立的量（全局过热标量 + 逐格崩坏数组），各有独立的累积率与
 * 恢复率，同一次伤害被扣两遍。那个形状能长出设计里本不存在的状态——某格已烧穿开洞而
 * 整体过热却很低，或整盾过热崩掉而表面一格未损。合并为一条线后，因果关系恢复正常。</p>
 *
 * <h2>耐久与视觉的耦合</h2>
 * 耐久损耗同时驱动"待机单元的可见度"：越破越显形。但有一个<b>显形阈值</b>
 * （{@link #显形起始损耗}）——轻微损耗完全隐形，否则挨一下盾就整颗浮出一层薄壳，
 * 把"哪里刚被打"这条更要紧的信息淹掉。故 {@link #待机最高不透明度} 不只是美术参数，
 * 它与阈值一起决定"什么时候该开始担心"。
 *
 * 翻译键格式: config.puellamagi.forceShield.xxx
 */
public class 力场护盾配置 {

    public static final ModConfigSpec SPEC;

    // ==================== 几何 ====================

    public static final ModConfigSpec.DoubleValue 护盾半径;
    public static final ModConfigSpec.IntValue 蜂巢频率;

    // ==================== 耐久 ====================

    public static final ModConfigSpec.DoubleValue 每点伤害耐久消耗;
    public static final ModConfigSpec.DoubleValue 每秒耐久回复;
    public static final ModConfigSpec.IntValue 崩解冷却时长;
    public static final ModConfigSpec.IntValue 主动关闭冷却时长;

    // ==================== 拦截 ====================

    public static final ModConfigSpec.DoubleValue 伤害减免比例;
    public static final ModConfigSpec.DoubleValue 推挤强度;
    public static final ModConfigSpec.BooleanValue 推挤玩家;

    // ---- 悬停投射物的推动（以飞行方向为轴的动量偏转）----

    public static final ModConfigSpec.DoubleValue 悬停推动系数;
    public static final ModConfigSpec.DoubleValue 悬停惯性质量;
    public static final ModConfigSpec.DoubleValue 悬停冲量倍率;
    public static final ModConfigSpec.DoubleValue 悬停单次推动上限;
    public static final ModConfigSpec.DoubleValue 悬停释放朝向阈值;

    // ==================== 视觉 ====================

    public static final ModConfigSpec.DoubleValue 待机基线不透明度;
    public static final ModConfigSpec.DoubleValue 待机最高不透明度;
    public static final ModConfigSpec.DoubleValue 显形起始损耗;
    public static final ModConfigSpec.IntValue 崩解时长;
    public static final ModConfigSpec.DoubleValue 崩解每格延迟;
    public static final ModConfigSpec.DoubleValue 崩解亮度;
    public static final ModConfigSpec.DoubleValue 崩解飞散距离;
    public static final ModConfigSpec.DoubleValue 崩解掠射削弱;
    public static final ModConfigSpec.DoubleValue 背面残留比例;
    public static final ModConfigSpec.DoubleValue 朝向聚焦指数;
    public static final ModConfigSpec.DoubleValue 半透格比例;
    public static final ModConfigSpec.DoubleValue 透明格比例;
    public static final ModConfigSpec.DoubleValue 浮现不透明度;
    public static final ModConfigSpec.DoubleValue 余波扩散格数;
    public static final ModConfigSpec.DoubleValue 每格攻击体积;
    public static final ModConfigSpec.DoubleValue 核心格数上限;
    public static final ModConfigSpec.DoubleValue 边缘现形比例;
    public static final ModConfigSpec.IntValue 浮现持续时长;
    public static final ModConfigSpec.IntValue 冲击波扩散时长;
    public static final ModConfigSpec.DoubleValue 开盾扫过不透明度;
    public static final ModConfigSpec.IntValue 开盾扫过时长;
    public static final ModConfigSpec.DoubleValue 开盾扫过厚度;

    // ---- 接触涟漪（自绘环形，非粒子）----

    public static final ModConfigSpec.IntValue 波纹时长;
    public static final ModConfigSpec.DoubleValue 波纹不透明度;
    public static final ModConfigSpec.DoubleValue 波纹环厚度;
    public static final ModConfigSpec.IntValue 波纹分段数;

    // ==================== 构建配置 ====================

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("forceShield");

        // -------- 几何 --------
        builder.push("geometry");

        护盾半径 = builder
                .translation("config.puellamagi.forceShield.geometry.radius")
                .comment(
                        "护盾球半径（方块）。以使用者身体中心为球心。",
                        "太小则贴身攻击会在视觉上穿进模型，太大则显得夸张且容易穿墙。",
                        "1.5 约等于'刚好包住一个玩家、伸手可及'的距离。"
                )
                .defineInRange("radius", 1.5, 0.5, 8.0);

        蜂巢频率 = builder
                .translation("config.puellamagi.forceShield.geometry.frequency")
                .comment(
                        "蜂巢密度（二十面体每条边的等分数，即测地线频率）。",
                        "单元数 = 10×频率²+2：1→12、2→42、3→92、4→162、5→252、6→362、7→492、8→642。",
                        "默认 3（92 个单元）。这是观感取舍而非性能取舍：",
                        "42 格时每格过大、球面读起来像低模多面体；",
                        "162 格时每格在半径 1.5 的球面上仅约 2cm，蜂巢结构退化成表面纹理，",
                        "远看糊成一片连续壳体，反而显得像实体外壳而非力场。",
                        "调大则更精细密集，每帧顶点量与网络同步量同步增长。",
                        "注意：本值必须与客户端一致才能正确显示（属于同一份配置，单机/服务器自动一致）。"
                )
                .defineInRange("frequency", 护盾巢体几何.默认频率,
                        护盾巢体几何.最小频率, 护盾巢体几何.最大频率);

        builder.pop();

        // -------- 耐久 --------
        builder.push("durability");

        每点伤害耐久消耗 = builder
                .translation("config.puellamagi.forceShield.durability.costPerDamage")
                .comment(
                        "【耐久·消耗】每拦下 1 点伤害，消耗多少耐久（耐久从 1.0 掉到 0 即崩解失效）。",
                        "0.05 = 累计拦下约 20 点伤害护盾崩解。",
                        "调高则护盾更脆（只能挡几下），调低则更耐久。",
                        "",
                        "注意这里的'1 点伤害'目前是攻击的【原始伤害】，尚未扣除护甲、附魔、",
                        "抗性提升与其他 mod 的减伤。故穿重甲时同一发攻击对护盾的消耗不会变小，",
                        "会出现'你不掉血、盾却掉得很多'的情况。此项为已知问题，待修。",
                        "",
                        "注意：护盾只有这<b>一条</b>耐久线。'过热'是耐久损耗的过程（越损越橙红越显形），",
                        "'崩坏'是耐久耗尽的结果（从受击点逐格瓦解），二者不是两笔独立的账。"
                )
                .defineInRange("costPerDamage", 0.05, 0.0, 1.0);

        每秒耐久回复 = builder
                .translation("config.puellamagi.forceShield.durability.regenPerSecond")
                .comment(
                        "【耐久·回复】不受击时每秒自然回复多少耐久。",
                        "决定'脱战后多久能恢复满状态'：0.1 = 从见底到全满约 10 秒。",
                        "调高则可以频繁进出战斗，调低则一场硬仗后需要长时间休整。"
                )
                .defineInRange("regenPerSecond", 0.1, 0.0, 1.0);

        崩解冷却时长 = builder
                .translation("config.puellamagi.forceShield.durability.cooldownTicks")
                .comment(
                        "【被打爆】崩解后的技能冷却（tick，20 tick = 1 秒）。",
                        "",
                        "这是护盾被打爆的惩罚窗口——数值越大，'打爆护盾'这件事的收益越高。",
                        "它会直接体现在技能栏的冷却转圈上，玩家不需要靠提示文字才知道为什么按不了。",
                        "",
                        "应明显长于 manualCooldownTicks（主动收手的冷却）：被打爆是失手，",
                        "主动关闭是战术选择，两者的代价不该一样。",
                        "也应不小于 collapseTicks（崩解动画时长），否则动画还没播完盾就能重开了。"
                )
                .defineInRange("cooldownTicks", 200, 0, 12000);

        主动关闭冷却时长 = builder
                .translation("config.puellamagi.forceShield.durability.manualCooldownTicks")
                .comment(
                        "【主动收手】玩家自己关闭护盾后的技能冷却（tick）。",
                        "",
                        "主动关闭不是失误，故惩罚很轻——这个值的主要作用是防连点刷同步包。",
                        "20（默认，1 秒）= 想开就能开，但按不出机关枪。",
                        "",
                        "与 cooldownTicks 的差距<b>就是</b>玩家'别把盾打爆'的动机来源。"
                )
                .defineInRange("manualCooldownTicks", 20, 0, 12000);

        builder.pop();

        // -------- 拦截 --------
        builder.push("mitigation");

        伤害减免比例 = builder
                .translation("config.puellamagi.forceShield.mitigation.reduction")
                .comment(
                        "护盾生效时减免多少比例的伤害。1.0 = 完全免疫，0.5 = 只受一半伤害。",
                        "注意：无论减免多少，被拦下的部分都会照常累积过热与崩坏，",
                        "所以'完全免疫'并不等于无敌——它只是把'掉血'换成了'掉盾'。"
                )
                .defineInRange("reduction", 1.0, 0.0, 1.0);

        // 注：投射物拦截方式（反弹/销毁/静止悬停）不在此处——它属于<b>玩家个人设置</b>。
        // 三者在强度上等价（伤害一律被护盾吃掉），差别只在观感与副作用（反弹可能伤到队友），
        // 属于"我自己怎么用"的偏好；由开服者替所有人一次性决定反而是越界。
        // 见 玩家设置项.护盾投射物拦截。

        推挤强度 = builder
                .translation("config.puellamagi.forceShield.mitigation.pushStrength")
                .comment(
                        "【物理阻挡】护盾把靠近的生物向外推的强度（每 tick 施加的速度增量）。",
                        "",
                        "力场是<b>有形的</b>：怪物不该像穿过空气一样贴到脸上再隔着盾打你。",
                        "推挤让'保持距离'成为护盾的实质功能之一，也让玩家看得出盾的边界在哪。",
                        "",
                        "0.08（默认）= 明显被挡住、贴不进来，但仍能缓慢顶着走（不是绝对壁垒）。",
                        "调 0 则完全不推（纯视觉护盾）；调太高会把怪物弹飞，观感夸张且可能被用来当武器。",
                        "",
                        "推力随'插入深度'递增：刚碰到盾面推力很小，越往里挤推得越狠，",
                        "故不会出现'站在边界上被反复弹动'的抖动。"
                )
                .defineInRange("pushStrength", 0.08, 0.0, 1.0);

        推挤玩家 = builder
                .translation("config.puellamagi.forceShield.mitigation.pushPlayers")
                .comment(
                        "护盾是否也推开其他玩家。",
                        "",
                        "false（默认）= 只推非玩家生物。这样队友能正常靠近、交易与协作不受影响，",
                        "而 PvP 中也不会出现'开个盾就把人顶开'这种带控制意味的效果。",
                        "true = 一视同仁，任何生物都被挡在外面。"
                )
                .define("pushPlayers", false);

        悬停推动系数 = builder
                .translation("config.puellamagi.forceShield.mitigation.hoverPushFactor")
                .comment(
                        "【静止悬停】你走动时，力场最多能把悬停中的投射物往外顶多远（相对你这一 tick 的位移）。",
                        "",
                        "先说清模型，否则这个数看不懂：投射物是冻在<b>世界坐标</b>上的，不是粘在盾面上。",
                        "你走开它原地不动；只有你<b>走近</b>、盾面把它吞进去时，才把它顶回盾面之外。",
                        "顶多远由三者取最小：",
                        "  实际推动 = min(需要顶出的距离, 你的位移长度 × 本系数, hoverPushCap)",
                        "",
                        "1.2（默认）= 力场比你走得稍快一点，所以正常走路能把它推着走、不会被你穿过去。",
                        "调 0 则完全不推：你会直接走过它（它仍冻着，直到超出范围才被放掉）。",
                        "调很高会让它在你刚一动时就被顶远，像被磁铁斥开。"
                )
                .defineInRange("hoverPushFactor", 1.2, 0.0, 20.0);

        悬停惯性质量 = builder
                .translation("config.puellamagi.forceShield.mitigation.hoverInertia")
                .comment(
                        "【静止悬停】投射物在偏转计算里'有多沉'。",
                        "",
                        "它与 hoverImpulseScale 是一对分子分母：真正决定偏转快慢的是两者的比值，",
                        "拆成两个数是为了让'力场多强'与'投射物多沉'能分别调整——",
                        "前者属于能力强度，后者属于世界的物理口径。",
                        "",
                        "1.0（默认）= 所有投射物一视同仁。若调高，则需要更久的推动才能改变它的去向。"
                )
                .defineInRange("hoverInertia", 1.0, 0.05, 20.0);

        悬停冲量倍率 = builder
                .translation("config.puellamagi.forceShield.mitigation.hoverImpulseScale")
                .comment(
                        "【静止悬停】把'顶出去多远'折算成'方向偏转多少'的倍率。",
                        "",
                        "推动改变的不只是位置，还有它<b>要去哪</b>：",
                        "  新动量 = 它的飞行方向 × 惯性质量 + 盾面法向 × (实际推动距离 × 本倍率)",
                        "以投射物自己的飞行方向为轴偏转，于是自带两种符合直觉的差异，无需分别配置：",
                        "  · 正面顶它（迎着来袭方向走）→ 两向量互相抵消，偏得慢，要顶一会儿才掀翻；",
                        "  · 侧身擦它（横着走）→ 垂直叠加，很快就滑到一边去。",
                        "",
                        "2.0（默认）= 顶一小段就能看出它的去向在变。",
                        "调 0 则只挪位置不改方向——那样它一松手仍朝原方向飞，会再撞回来。"
                )
                .defineInRange("hoverImpulseScale", 2.0, 0.0, 20.0);

        悬停单次推动上限 = builder
                .translation("config.puellamagi.forceShield.mitigation.hoverPushCap")
                .comment(
                        "【静止悬停】单 tick 最多把它顶出多远（方块）。",
                        "",
                        "这是一道安全阀而非手感参数：玩家可能瞬移、被弹射、或因卡顿补帧而一 tick",
                        "移动很远。没有上限时投射物会跟着瞬移一大段，看起来像被凭空甩飞。",
                        "",
                        "0.5（默认）足够跟上冲刺；调很小则冲刺时你会穿过它（它随后因超出范围被放掉）。"
                )
                .defineInRange("hoverPushCap", 0.5, 0.0, 5.0);

        悬停释放朝向阈值 = builder
                .translation("config.puellamagi.forceShield.mitigation.hoverReleaseFacing")
                .comment(
                        "【静止悬停】被推偏到什么程度就放它走（方向与'指向你'的夹角余弦下限）。",
                        "",
                        "为什么需要这条：投射物被拨开之后就不再威胁你了，继续托着它毫无意义，",
                        "还会让玩家觉得'怎么推都推不掉'。一旦它不再朝着你，就该松手让它飞走。",
                        "",
                        "0.1（默认）≈ 偏离 84° 即释放，也就是'基本不再冲着我来'就放手。",
                        "调高（如 0.7）会变成'必须偏得很少就放'，等于几乎不托住；",
                        "调 -1 则永不因偏转而释放，只能靠走远脱离。"
                )
                .defineInRange("hoverReleaseFacing", 0.1, -1.0, 1.0);

        builder.pop();

        // -------- 视觉 --------
        builder.push("visual");

        待机基线不透明度 = builder
                .translation("config.puellamagi.forceShield.visual.idleBaseAlpha")
                .comment(
                        "【待机可见度】毫无过热时，待机单元的不透明度。默认 0 = 完全隐形。",
                        "",
                        "为什么默认隐形：护盾是'透明力场'，平时就不该挡着视线——它只在有事发生时现形。",
                        "玩家确认'我的盾开着吗'由开盾瞬间的整体闪现负责（见 revealAlpha / revealTicks），",
                        "故不需要靠常驻可见度来兜底。",
                        "",
                        "本项仍保留为配置项，是为了让'想让盾一直微微可见'成为一个选择；",
                        "调高则盾常态显形，同时会压缩'越热越显形'的预警梯度（因为起点已经不低了）。"
                )
                .defineInRange("idleBaseAlpha", 0.0, 0.0, 1.0);

        待机最高不透明度 = builder
                .translation("config.puellamagi.forceShield.visual.idleMaxAlpha")
                .comment(
                        "【耐久预警】耐久耗尽(损耗 1.0)时，未被击中的'待机'单元有多不透明（0=看不见，1=完全实心）。",
                        "",
                        "待机不透明度的完整规则：损耗低于 revealThreshold 时恒为 0（完全隐形），",
                        "跨过阈值后在 [idleBaseAlpha, 本值] 之间随损耗线性上升。",
                        "",
                        "这是玩家判断'还能不能再吃一发'的主要读数——护盾没有血条，全靠看：",
                        "盾越显形、越橙红，就越接近崩解。与 revealThreshold 配合，它只在",
                        "真正危险时才占用视觉，而不是挨一下就糊一层雾。"
                )
                .defineInRange("idleMaxAlpha", 0.45, 0.0, 1.0);

        显形起始损耗 = builder
                .translation("config.puellamagi.forceShield.visual.revealThreshold")
                .comment(
                        "【显形阈值】耐久损耗达到多少（0~1）才开始整体显形。低于此值时护盾完全隐形。",
                        "",
                        "为什么需要这个死区：若从损耗 0 就开始显形，挨一下盾就会整颗浮出一层薄壳，",
                        "而耐久要好几秒才回满 → 战斗中盾几乎一直糊着一层雾，把'哪里刚被打'这条",
                        "真正要紧的信息淹掉。",
                        "",
                        "0.35（默认）= 掉了三成半耐久才开始现形。于是'盾浮出来'本身就是一个明确的",
                        "警告信号（该撤了），而不是常态背景。调 0 则回到'一挨打就整体显形'的旧行为。"
                )
                .defineInRange("revealThreshold", 0.35, 0.0, 0.99);

        崩解时长 = builder
                .translation("config.puellamagi.forceShield.visual.collapseTicks")
                .comment(
                        "【崩解动画】耐久耗尽后，整面盾从受击点开始逐格瓦解所需的总时长（tick，20 = 1 秒）。",
                        "",
                        "崩解不是整球同时消失——那只是'盾突然没了'，读不出因果。它从最后那一击的落点",
                        "开始，一格接一格碎裂剥落，玩家因此看得出'是这一发打爆了我的盾'。",
                        "",
                        "太短则一闪而过看不清瓦解过程，太长则盾已失效却还在屏幕上挂着一堆碎片。",
                        "本值应不大于 cooldownTicks，否则动画还没播完盾就能重开了。",
                        "",
                        "45（默认，约 2.2 秒）= 看得清'一圈锋面荡开、碎片向外飞散'的完整过程。",
                        "早期版本取 26 时实测'根本认不出那是瓦解'——时长不够是原因之一。"
                )
                .defineInRange("collapseTicks", 45, 1, 200);

        崩解亮度 = builder
                .translation("config.puellamagi.forceShield.visual.collapseAlpha")
                .comment(
                        "【崩解】瓦解锋面扫过某格时该格亮起的不透明度。",
                        "",
                        "为什么崩解要有<b>自己</b>的亮度而不复用开盾扫过的值：崩解是整个技能里",
                        "最重的一次事件（盾没了），它必须压过同屏的一切其他表现。而它偏偏",
                        "处境最不利——那一刻护盾已关闭、待机层几近透明，没有任何底色托着它。",
                        "",
                        "1.0（默认）= 锋面拉满。配合 collapseGlareReduction，这是'一眼就知道盾碎了'的来源。",
                        "早期版本复用 activationSweepAlpha(0.85) 并连乘三重衰减，实测正面只剩约 0.15 → 几乎看不见。"
                )
                .defineInRange("collapseAlpha", 1.0, 0.0, 1.0);

        崩解飞散距离 = builder
                .translation("config.puellamagi.forceShield.visual.collapseScatterDistance")
                .comment(
                        "【崩解】碎片向外飞散的距离（占护盾半径的比例）。",
                        "",
                        "为什么是向<b>外</b>飞而不是向心塌缩：塌缩是'被吸进去'，读作消失；",
                        "而'碎裂'的直觉是<b>炸开</b>——碎片脱离原位、越飞越远越淡。",
                        "向外飞同时让碎片离开球面，于是那一圈锋面在几何上就散了架，",
                        "而不只是颜色变淡（早期版本只做塌缩，实测'认不出是瓦解'的另一半原因）。",
                        "",
                        "0.35（默认）= 碎片飞出约三分之一个半径后消失，看得出脱离但不会糊满屏幕。",
                        "调 0 则碎片留在原位只是淡出（退回旧观感）。"
                )
                .defineInRange("collapseScatterDistance", 0.35, 0.0, 3.0);

        崩解掠射削弱 = builder
                .translation("config.puellamagi.forceShield.visual.collapseGlareReduction")
                .comment(
                        "【崩解】瓦解期间把'掠射衰减'削弱多少（0~1，1 = 完全不衰减）。",
                        "",
                        "掠射衰减让正对视线的部分很淡、只有球轮廓浓（那是薄壳感的来源，见 grazing 相关注释）。",
                        "这对完好的护盾是对的，但对崩解<b>是灾难</b>：玩家通常正面看着自己的盾，",
                        "于是最该被看见的瓦解锋面恰好落在最淡的区域——实测正面亮度只剩两成半。",
                        "",
                        "0.8（默认）= 崩解时基本无视掠射衰减，正面也能看清碎裂；",
                        "仍留 0.2 是为了保持一点'壳'的立体感，不至于变成一张平贴的光斑。"
                )
                .defineInRange("collapseGlareReduction", 0.8, 0.0, 1.0);

        背面残留比例 = builder
                .translation("config.puellamagi.forceShield.visual.backsideAlphaRatio")
                .comment(
                        "【朝向不对称】背向受力面的那一侧，显形浓度只保留正面的多少比例（0~1）。",
                        "",
                        "为什么必须小于 1：若各方向一律同浓度，护盾就是一个<b>均匀的球壳</b>，",
                        "无论怎么调 alpha 都读作'一个完整的球'，非常难看。真实的力场应当有明确的",
                        "受力侧——朝着来袭方向那一面顶得实，背面几乎虚掉。",
                        "",
                        "0.12（默认）= 背面只剩一成出头，读作'那边基本是空的'但仍有一丝轮廓；",
                        "调 0 则背面完全消失（半个球，可能过于突兀）；调 1 则退回难看的完整球体。",
                        "",
                        "参考方向取最近一次受击的来向。本项只影响过热显形与崩解，",
                        "受击光斑本身已经是局部的，不受影响。"
                )
                .defineInRange("backsideAlphaRatio", 0.12, 0.0, 1.0);

        朝向聚焦指数 = builder
                .translation("config.puellamagi.forceShield.visual.facingFocusExponent")
                .comment(
                        "【朝向不对称】浓度向受力面集中的程度（指数，>1 越集中）。",
                        "",
                        "1 = 从正面到背面线性过渡，实虚交界很宽、像被均匀压暗的球；",
                        "2.2（默认）= 只有正面那一片明显显形，侧面迅速转虚 → '一块挡在前面的力场'；",
                        "调更大则实的区域收成一小块，像一面小盾牌而不是包裹全身的球。"
                )
                .defineInRange("facingFocusExponent", 2.2, 0.2, 8.0);

        半透格比例 = builder
                .translation("config.puellamagi.forceShield.visual.dimCellRatio")
                .comment(
                        "【显形分层】有多大比例的格子只以'半透明'显形（0~1）。",
                        "",
                        "为什么要分层：即使有了朝向不对称，正面那一片若所有格子同浓度，",
                        "仍会读作一整块实心板。让一部分格子明显更淡，蜂巢就有了疏密层次——",
                        "力场看起来是由许多强弱不等的单元<b>拼</b>出来的，而不是一张贴图。",
                        "",
                        "0.3（默认）= 约三成格子半透。哪些格子被选中由格子索引固定决定（不闪烁）。"
                )
                .defineInRange("dimCellRatio", 0.3, 0.0, 1.0);

        透明格比例 = builder
                .translation("config.puellamagi.forceShield.visual.hollowCellRatio")
                .comment(
                        "【显形分层】有多大比例的格子<b>完全不显形</b>（0~1），即使过热拉满也保持透明。",
                        "",
                        "这是'绝不是纯实心'的最后保险：总有少量缺口让背景透过来，",
                        "护盾因此永远读作一层有孔隙的能量网，而不是一个封闭外壳。",
                        "",
                        "0.12（默认）= 约一成出头的格子恒透明。不宜调太高，否则蜂巢会显得破破烂烂",
                        "（那是崩解该有的样子，不该在完好时出现）。",
                        "",
                        "注意：本项与 dimCellRatio 合计应明显小于 1，否则显形的格子太少、看不出盾。"
                )
                .defineInRange("hollowCellRatio", 0.12, 0.0, 1.0);

        崩解每格延迟 = builder
                .translation("config.puellamagi.forceShield.visual.collapseDelayPerCell")
                .comment(
                        "【崩解动画】瓦解波前每向外扩散一格，该格延迟多少 tick 才开始碎（决定扩散速度）。",
                        "",
                        "0 = 整球同时开始碎（退化成'一起消失'，丢掉方向感）；",
                        "1.2（默认）= 波前以约每 tick 一格的速度荡开，既看得出扩散方向，也不会慢到拖沓；",
                        "调大则瓦解像慢慢蔓延的裂纹（注意别让最远的格子超出 collapseTicks，那样它们会直接跳过动画）。"
                )
                .defineInRange("collapseDelayPerCell", 1.2, 0.0, 20.0);

        浮现不透明度 = builder
                .translation("config.puellamagi.forceShield.visual.impactAlpha")
                .comment(
                        "被击中处单元浮现瞬间的不透明度（之后随时间衰减回待机状态）。",
                        "明显高于待机值，才能形成'受击处啪地亮一片'的冲击感。"
                )
                .defineInRange("impactAlpha", 0.9, 0.0, 1.0);

        每格攻击体积 = builder
                .translation("config.puellamagi.forceShield.visual.blocksPerCell")
                .comment(
                        "【受击范围·基准】多大的攻击算'占一格'（取来袭物体碰撞箱的最大边长，单位：方块）。",
                        "",
                        "受击核心区的大小由<b>打过来的东西有多大</b>决定，而不是一个固定值：",
                        "箭矢细小 → 只点亮命中的那一格；史莱姆/苦力怕爆炸body很大 → 核心覆盖好几格。",
                        "这让'被什么打了'成为可以从盾上读出来的信息。",
                        "",
                        "0.5（默认）= 边长半格以内的东西算一格。箭矢碰撞箱 0.5 → 恰好一格；",
                        "玩家/僵尸 0.6 → 约 1.2 格；大史莱姆 2.04 → 约 4 格。",
                        "调小则同样的攻击占更多格（整体余波变大），调大则更集中。"
                )
                .defineInRange("blocksPerCell", 0.5, 0.05, 8.0);

        核心格数上限 = builder
                .translation("config.puellamagi.forceShield.visual.impactCoreMaxCells")
                .comment(
                        "【受击范围·封顶】核心区最多能覆盖多少格，防止超大碰撞箱（巨型 boss、模组实体）",
                        "把整面盾一次点满、失去方向感。",
                        "",
                        "4 = 最多铺到'正中格 + 三圈'。调 1 则退化为'永远只亮命中那一格'（与体积无关）。"
                )
                .defineInRange("impactCoreMaxCells", 4.0, 1.0, 30.0);

        余波扩散格数 = builder
                .translation("config.puellamagi.forceShield.visual.rippleCells")
                .comment(
                        "【受击范围·余波】核心区之外再向外扩散几格'被能量波及而短暂现形'的白环。",
                        "纯视觉参数，不影响伤害与崩坏。",
                        "",
                        "核心区（大小随攻击体积变化）染成冲击蓝、亮度最高；白环保持力场本色的白、明显更淡，",
                        "两者构成'蓝心 + 白环'的受击观感，玩家因此能一眼看出这一发打在哪儿。",
                        "",
                        "1（默认）= 核心外再亮一圈邻格。调 0 则没有白环，只有核心区硬边亮起；",
                        "调大则余波铺得很开（会显得整面盾都在发光，方向感变弱）。"
                )
                .defineInRange("rippleCells", 1.0, 0.0, 30.0);

        边缘现形比例 = builder
                .translation("config.puellamagi.forceShield.visual.impactRingAlphaRatio")
                .comment(
                        "白环（核心外那圈'被波及而现形'的单元）的不透明度相对 impactAlpha 的比例。",
                        "0.45 = 白环只有蓝心四成半的浓度 → 现形但明显更淡，主次分明。",
                        "调到 1.0 则白环与蓝心同浓，'冲击点'的视觉焦点被削弱。"
                )
                .defineInRange("impactRingAlphaRatio", 0.45, 0.0, 1.0);

        浮现持续时长 = builder
                .translation("config.puellamagi.forceShield.visual.impactFadeTicks")
                .comment(
                        "受击浮现从最亮衰减回待机状态所需的时长（tick，20 = 1 秒）。",
                        "调短则闪一下就消失（干脆），调长则余辉绵长（华丽但可能显得黏腻）。"
                )
                .defineInRange("impactFadeTicks", 30, 1, 200);

        冲击波扩散时长 = builder
                .translation("config.puellamagi.forceShield.visual.rippleTicks")
                .comment(
                        "受击后'亮起'从命中点向外扩散铺满整个影响范围所需时长（tick）。",
                        "这让浮现是一圈涟漪式地荡开，而不是整片同时亮起。",
                        "应明显小于浮现持续时长，否则还没扩散完就已经在褪色了。"
                )
                .defineInRange("rippleTicks", 6, 1, 100);

        开盾扫过不透明度 = builder
                .translation("config.puellamagi.forceShield.visual.activationSweepAlpha")
                .comment(
                        "【开盾确认】开启护盾时，'现形波前'扫过某处时该处亮起多少不透明度。",
                        "",
                        "为什么是扫过而不是整体闪一下：待机不透明度为 0（护盾平时完全隐形），",
                        "需要一次明确的'已开启'反馈。若整张球同时亮到最亮再褪去，观感是",
                        "'糊了一团白球'——既看不出护盾的结构，也没有'力场正在生成'的过程感。",
                        "改为一条波前自头顶扫到脚底，护盾像是被逐层构筑出来的，",
                        "顺带把蜂巢的球面结构一路展示了一遍。",
                        "",
                        "调 0 则完全没有开盾提示（不推荐）。"
                )
                .defineInRange("activationSweepAlpha", 0.85, 0.0, 1.0);

        开盾扫过时长 = builder
                .translation("config.puellamagi.forceShield.visual.activationSweepTicks")
                .comment(
                        "现形波前从头顶扫到脚底所需时长（tick，20 = 1 秒）。",
                        "太短则一闪而过看不清扫的过程，太长则开盾后要等很久盾才彻底隐形。"
                )
                .defineInRange("activationSweepTicks", 14, 1, 200);

        开盾扫过厚度 = builder
                .translation("config.puellamagi.forceShield.visual.activationSweepBandWidth")
                .comment(
                        "现形波前的厚度（占护盾直径的比例 0~1）。",
                        "",
                        "决定'同时亮着的是一条细环还是一大片'：",
                        "0.1 = 一条锐利的细环扫过，结构感最强但每一刻只看得见一小圈；",
                        "0.35（默认）= 一条较宽的光带，既有扫过的方向感，也能一眼看出这是个球；",
                        "接近 1.0 则整球几乎同时亮起，退化成'整体闪一下'。",
                        "",
                        "波前中心最亮，向两侧线性淡出到 0，故厚度也决定了'亮起→隐去'的柔和程度。"
                )
                .defineInRange("activationSweepBandWidth", 0.35, 0.02, 1.0);

        // -------- 接触涟漪 --------
        //
        // 为什么涟漪是自绘环形而不是粒子：粒子只能表达"一堆小东西飘散"，
        // 拿它拼环必然是若干散点绕成一圈，放大看就是一串马赛克方块——
        // 无论怎么调数量与大小都改不掉，因为形状根本不是环。
        // 自绘的环是真的环：半径连续扩张、边缘连续变淡，且与蜂巢共用加法混合，观感统一。

        波纹时长 = builder
                .translation("config.puellamagi.forceShield.visual.rippleTicks")
                .comment(
                        "一圈接触涟漪从荡开到消失的时长（tick，20 = 1 秒）。",
                        "",
                        "太短则来不及看清扩张过程，只剩一下闪光；",
                        "太长则悬停期间的多圈涟漪会同时挂在盾上，糊成一片。"
                )
                .defineInRange("rippleTicks", 18, 2, 200);

        波纹不透明度 = builder
                .translation("config.puellamagi.forceShield.visual.rippleAlpha")
                .comment(
                        "涟漪刚荡开时的峰值不透明度（0~1），随扩张线性淡出到 0。",
                        "",
                        "它与 impactAlpha（受击光斑）表达的是同一次接触的两个层面：",
                        "光斑说'这一片被打了'，涟漪说'冲击正从这一点扩散开'。",
                        "故本值不宜高于 impactAlpha，否则环会盖过光斑，反而读不出命中位置。"
                )
                .defineInRange("rippleAlpha", 0.55, 0.0, 1.0);

        波纹环厚度 = builder
                .translation("config.puellamagi.forceShield.visual.rippleBandWidth")
                .comment(
                        "环带的厚度（占该圈当前半径的比例 0~1）。",
                        "",
                        "0.15（默认）= 一条清晰的细环向外荡开；",
                        "调大则更像一片扩散的光晕，结构感变弱；",
                        "调到很小会因为屏幕像素不足而出现断续闪烁。"
                )
                .defineInRange("rippleBandWidth", 0.15, 0.02, 1.0);

        波纹分段数 = builder
                .translation("config.puellamagi.forceShield.visual.rippleSegments")
                .comment(
                        "环的圆周分段数（决定它有多圆）。",
                        "",
                        "24（默认）在贴脸观察时已看不出棱角；调低会明显呈多边形，",
                        "调高只增加顶点量而肉眼无差别（涟漪本身很淡且转瞬即逝）。"
                )
                .defineInRange("rippleSegments", 24, 6, 96);

        builder.pop();

        builder.pop();

        SPEC = builder.build();
    }

    // ==================== 便捷获取方法 ====================

    /** 护盾球半径（方块）。 */
    public static double 获取护盾半径() {
        return 护盾半径.get();
    }

    /** 一圈接触涟漪的时长（tick）。 */
    public static int 获取波纹时长() {
        return 波纹时长.get();
    }

    /** 涟漪刚荡开时的峰值不透明度。 */
    public static float 获取波纹不透明度() {
        return 波纹不透明度.get().floatValue();
    }

    /** 环带厚度（占当前半径的比例）。 */
    public static float 获取波纹环厚度() {
        return 波纹环厚度.get().floatValue();
    }

    /** 环的圆周分段数。 */
    public static int 获取波纹分段数() {
        return 波纹分段数.get();
    }

    /** 蜂巢频率（二十面体每条边的等分数；单元数 = 10×频率²+2）。 */
    public static int 获取蜂巢频率() {
        return 蜂巢频率.get();
    }

    /** 每点伤害消耗多少耐久。 */
    public static float 获取每点伤害耐久消耗() {
        return 每点伤害耐久消耗.get().floatValue();
    }

    /** 每 tick 的耐久回复量（由"每秒"换算，调用方无需关心换算）。 */
    public static float 获取每tick耐久回复() {
        return 每秒耐久回复.get().floatValue() / 20f;
    }

    /** 崩解（被打爆）后的冷却 tick。这也是动态 CD 的<b>上端</b>。 */
    public static int 获取崩解冷却时长() {
        return 崩解冷却时长.get();
    }

    /** 主动关闭后的冷却 tick。这也是动态 CD 的<b>下端</b>（毫发无伤时收手）。 */
    public static int 获取主动关闭冷却时长() {
        return 主动关闭冷却时长.get();
    }

    /**
     * 按<b>关闭那一刻剩余的盾量</b>求本次该吃多久的冷却（tick）。
     *
     * <h3>为什么 CD 必须是连续的，而不是"主动/被打爆"两个档</h3>
     * 分成两档会造出一个荒谬的最优解：盾快破了就<b>赶紧自己按掉</b>，用 1 秒的代价
     * 免掉 10 秒的惩罚。于是"盾被打爆"这件事永远不会发生在会玩的人身上，
     * 崩解惩罚形同虚设，而"抢在破盾前收手"这种和防御毫无关系的操作反倒成了核心技巧。
     *
     * <p>把 CD 做成耐久的连续函数后，代价<b>只取决于你消耗了多少盾</b>，
     * 与"是谁按下的关闭"无关：满盾收手几乎无代价，剩一丝血收手 ≈ 被打爆，
     * 提前松手能省下的那点 CD 恰好等于你省下的那点盾。于是玩家不再需要
     * 盯着盾量卡按键时机，只需要判断"这波还挡不挡得住"——那才是这个技能该有的决策。</p>
     *
     * <h3>为什么两端复用已有的两个配置项</h3>
     * 不新增"最短/最长 CD"，而是直接把 manualCooldownTicks 当耐久满时的下端、
     * cooldownTicks 当耐久耗尽时的上端。这两项原本的语义（收手很轻、被打爆很重）
     * 正好就是这条线的两个端点，各自的注释与调参直觉全部继续成立；
     * 另立两个新项只会让同一件事有两处真相，且迟早互相矛盾。
     *
     * <h3>为什么参数是"比例"而不是"还剩多少点盾"</h3>
     * 这一条对将来的<b>出力档位</b>（按投入的魔力放大护盾容量）是必要的：出力会让
     * 同样的"一格盾"代表不同的绝对量。若本方法按绝对量算 CD，那么高出力的盾
     * 挡完一样多的伤害后剩余绝对量更大 → CD 反而更短，等于<b>出力越高惩罚越轻</b>，
     * 高出力会变成无脑最优。改用 0~1 的比例后，CD 只反映"你把这面盾用掉了几成"，
     * 与它总共有多厚无关，出力便只影响"能挡多久"而不附带 CD 折扣。
     *
     * <p>同理，这也让"开盾途中切换出力"不需要任何额外处理：容量被重新缩放时
     * 比例本身不变（见 {@code 护盾数据} 的耐久度就是比例量），故正在计时的判定
     * 与将来的 CD 结算都不会因为一次调档而跳变。</p>
     *
     * @param 耐久度 关闭那一刻的耐久 0~1（1 = 完好，0 = 被打爆）
     * @return 本次冷却 tick；已含"被打爆 = 上端"这一情形（耐久 0 时自然取到上端）
     */
    public static int 求冷却时长(float 耐久度) {
        int 下端 = 获取主动关闭冷却时长();
        int 上端 = 获取崩解冷却时长();
        // 损耗越深 → CD 越长。耐久 1 → 下端；耐久 0（被打爆）→ 上端。
        float 损耗 = Math.max(0f, Math.min(1f, 1f - 耐久度));
        return Math.round(下端 + (上端 - 下端) * 损耗);
    }

    /** 伤害减免比例 0~1。 */
    public static float 获取伤害减免比例() {
        return 伤害减免比例.get().floatValue();
    }

    /** 推挤强度（每 tick 速度增量）；0 = 不推。 */
    public static double 获取推挤强度() {
        return 推挤强度.get();
    }

    /** 是否也推开其他玩家。 */
    public static boolean 是否推挤玩家() {
        return 推挤玩家.get();
    }

    /** 单 tick 推动距离相对玩家位移的上限系数。 */
    public static double 获取悬停推动系数() {
        return 悬停推动系数.get();
    }

    /** 悬停投射物在偏转计算中的惯性质量。 */
    public static double 获取悬停惯性质量() {
        return 悬停惯性质量.get();
    }

    /** 推动距离折算成偏转冲量的倍率。 */
    public static double 获取悬停冲量倍率() {
        return 悬停冲量倍率.get();
    }

    /** 单 tick 推动距离的绝对上限（方块）。 */
    public static double 获取悬停单次推动上限() {
        return 悬停单次推动上限.get();
    }

    /** 偏转后仍算"朝向持有者"的余弦下限；低于它即释放。 */
    public static double 获取悬停释放朝向阈值() {
        return 悬停释放朝向阈值.get();
    }

    /** 零过热时待机单元的不透明度（保证"开了盾看得见"）。 */
    public static float 获取待机基线不透明度() {
        return 待机基线不透明度.get().floatValue();
    }

    /** 过热满时待机单元的不透明度上限。 */
    public static float 获取待机最高不透明度() {
        return 待机最高不透明度.get().floatValue();
    }

    /** 耐久损耗达到多少才开始显形（低于此值时待机单元完全隐形）。 */
    public static float 获取显形起始损耗() {
        return 显形起始损耗.get().floatValue();
    }

    /**
     * 按耐久损耗求待机单元不透明度。
     *
     * <h3>为什么要有"显形阈值"这个死区</h3>
     * 若从损耗 0 就线性起步，那么<b>挨一下</b>护盾就会整颗浮出一层薄壳，
     * 而耐久要好几秒才回满 → 战斗中盾几乎一直糊着一层雾，把"哪里刚被打"
     * 这条真正要紧的信息淹掉（本项目实测过这个问题）。
     *
     * <p>加一个起始阈值后，轻微损耗完全不显形——护盾保持它该有的隐形；
     * 只有真正被打到<b>该担心了</b>的程度才开始整体现形，于是"盾浮出来"
     * 这件事本身就是一个明确的警告信号，而不是常态背景。</p>
     *
     * <p>阈值之上重新归一化到 [基线, 上限]：跨过阈值那一刻从基线起步，
     * 耐久耗尽时达到上限，梯度完整保留而不是被阈值截掉一段。</p>
     *
     * @param 损耗度 0~1（0 = 完好，1 = 耐久耗尽）
     */
    public static float 求待机不透明度(float 损耗度) {
        float 阈值 = Math.max(0f, Math.min(0.99f, 获取显形起始损耗()));
        float 损耗 = Math.max(0f, Math.min(1f, 损耗度));
        if (损耗 <= 阈值) {
            return 0f; // 死区：还没伤到该担心的程度，保持完全隐形
        }
        // 阈值 → 1 重新映射到 0 → 1，梯度不被阈值吃掉
        float t = (损耗 - 阈值) / (1f - 阈值);
        float 基线 = 获取待机基线不透明度();
        float 上限 = 获取待机最高不透明度();
        return 基线 + (上限 - 基线) * t;
    }

    /** 崩解锋面的峰值不透明度。 */
    public static float 获取崩解亮度() {
        return 崩解亮度.get().floatValue();
    }

    /** 碎片向外飞散的距离（占半径比例）。 */
    public static float 获取崩解飞散距离() {
        return 崩解飞散距离.get().floatValue();
    }

    /** 崩解期间掠射衰减被削弱的程度 0~1。 */
    public static float 获取崩解掠射削弱() {
        return 崩解掠射削弱.get().floatValue();
    }

    /** 背面显形浓度相对正面的比例。 */
    public static float 获取背面残留比例() {
        return 背面残留比例.get().floatValue();
    }

    /** 浓度向受力面集中的指数。 */
    public static double 获取朝向聚焦指数() {
        return 朝向聚焦指数.get();
    }

    /**
     * 求某单元的<b>朝向权重</b> 0~1：正对受力面为 1，背面降到 {@code backsideAlphaRatio}。
     *
     * <h3>为什么护盾绝不能各方向同浓度</h3>
     * 均匀的球壳无论把 alpha 压到多低，都读作"一个完整的球"——这是观感上最难看的形态。
     * 真实的力场有明确的受力侧：顶住来袭方向的那一面实，背面几乎虚掉。
     * 于是"盾朝哪边扛着"本身成为可读信息，而不只是一层包裹。
     *
     * <p>与 {@code 求掠射权重} 的分工不能混：掠射衰减是<b>观察者相关</b>的
     * （绕球对称，只让轮廓比正面浓，仍是个对称球）；本方法是<b>世界相关</b>的不对称，
     * 所有观察者看到同一侧实。两者相乘才既有薄壳的通透感、又有明确的受力面。</p>
     *
     * @param 点积 单元中心方向与受力方向的点积（两者均为单位向量）
     */
    public static float 求朝向权重(double 点积) {
        // 点积 1（正对）→ 1；-1（背面）→ 0
        double t = Math.max(0.0, Math.min(1.0, (点积 + 1.0) * 0.5));
        double 曲线 = Math.pow(t, Math.max(0.2, 获取朝向聚焦指数()));
        float 背面 = Math.max(0f, Math.min(1f, 获取背面残留比例()));
        return (float) (背面 + (1.0 - 背面) * 曲线);
    }

    /** 半透明层的格子占比。 */
    public static double 获取半透格比例() {
        return 半透格比例.get();
    }

    /** 恒透明（不显形）层的格子占比。 */
    public static double 获取透明格比例() {
        return 透明格比例.get();
    }

    /**
     * 求某单元的<b>分层浓度系数</b>：1 = 满显形，较小值 = 半透，0 = 恒透明。
     *
     * <h3>为什么要分层</h3
     * 即使有了朝向不对称，正面那一片若所有格子同浓度，仍读作一整块实心板。
     * 让一部分格子明显更淡、少量格子完全不显形，蜂巢就有了疏密层次——
     * 力场看起来是由许多强弱不等的单元<b>拼</b>出来的，且永远留着孔隙让背景透过来，
     * 于是无论过热拉到多满都不会糊成一个封闭外壳。
     *
     * <h3>为什么用索引哈希而不是随机数</h3>
     * 分层必须<b>逐帧稳定</b>：每帧重摇会让格子疯狂闪烁。用索引的确定性哈希，
     * 同一格永远落在同一层，且分布上足够零散（不会出现整片连续的空洞）。
     * 也因此不需要任何存储——分层是索引的纯函数。
     *
     * @param 索引 单元索引
     */
    public static float 求分层系数(int 索引) {
        // 乘一个大奇数再取低位：相邻索引被打散到不同层，避免出现成片的连续空洞。
        // 用 Math.abs 前先取模，且用 long 运算，避免 int 溢出后取模得到负数。
        long 散列 = Math.abs((索引 * 2654435761L) % 1000L);
        double 位置 = 散列 / 1000.0;

        double 透明占比 = Math.max(0.0, Math.min(1.0, 获取透明格比例()));
        if (位置 < 透明占比) {
            return 0f; // 恒透明：孔隙，永不显形
        }
        double 半透占比 = Math.max(0.0, Math.min(1.0 - 透明占比, 获取半透格比例()));
        if (位置 < 透明占比 + 半透占比) {
            return 0.35f; // 半透：明显更淡，制造疏密层次
        }
        return 1f; // 满显形
    }

    /** 崩解动画总时长（tick）。 */
    public static int 获取崩解时长() {
        return 崩解时长.get();
    }

    /** 崩解波前每向外一格的延迟（tick）。 */
    public static double 获取崩解每格延迟() {
        return 崩解每格延迟.get();
    }

    /**
     * 求某单元在崩解动画中的"瓦解进度" 0~1（0 = 还完好，1 = 已彻底消失）。
     *
     * <h3>模型：从受击点向外扩散的瓦解波</h3
     * 崩解不是整球同时消失——那只是"盾突然没了"，读不出因果。真正的表现是
     * <b>从最后那一击的落点开始</b>，一格接一格地碎裂剥落，玩家因此看得出
     * "是这一发打爆了我的盾"。
     *
     * <p>实现上给每个单元一个<b>起始延迟</b>：离崩解中心几格，就晚几格的时间开始碎。
     * 各单元随后在剩余时间里各自走完自己的瓦解进度。故不需要逐格状态，
     * 只要知道"崩解开始于何时"与"这格离中心多远"。</p>
     *
     * @param 已过tick   崩解开始至今（含帧内进度）
     * @param 离中心格数 本单元到崩解中心的距离（格）
     * @return 0~1 的瓦解进度
     */
    public static float 求崩解进度(float 已过tick, double 离中心格数) {
        if (已过tick <= 0f) {
            return 0f;
        }
        double 延迟 = Math.max(0.0, 离中心格数) * Math.max(0.0, 获取崩解每格延迟());
        float 本格已过 = (float) (已过tick - 延迟);
        if (本格已过 <= 0f) {
            return 0f; // 波前还没扫到这一格
        }
        // 单格瓦解用掉的时间：总时长里扣掉波前推进所占的部分，至少留 1 tick
        int 总时长 = Math.max(1, 获取崩解时长());
        float 单格时长 = Math.max(1f, 总时长 * 0.45f);
        return Math.min(1f, 本格已过 / 单格时长);
    }

    /**
     * 求某单元在崩解波前上的<b>亮带强度</b> 0~1（正在碎的那一圈最亮）。
     *
     * <h3>为什么瓦解也要有一条亮带</h3>
     * 只让格子"逐渐变淡直到消失"，读起来是<b>一片片就地褪色</b>，看不出方向，
     * 也失去了开盾时那种"一道波扫过去"的观感。真正的崩解应当是：波前扫到某格时
     * 它先<b>猛亮一下</b>（能量在此处溃散），随即迅速暗下去消失。于是亮带本身
     * 勾出了一圈正在碎裂的锋面，从受击点一圈圈荡开——与开盾扫过同一种语言，
     * 只是起点从头顶换成了落点。
     *
     * <p>用瓦解进度本身来定形：刚开始碎（进度 0）时亮度冲到最高，碎到一半后迅速归零。
     * 这样不必再引入独立的时间轴，也就不可能与瓦解进度失步（两条时间轴各算一次
     * 迟早会出现"亮带已经过去了、格子却还没开始碎"这种撕裂）。</p>
     *
     * @param 瓦解进度 {@link #求崩解进度} 的结果
     */
    public static float 求崩解亮带强度(float 瓦解进度) {
        if (瓦解进度 <= 0f || 瓦解进度 >= 1f) {
            return 0f; // 还没开始碎 / 已经碎没
        }
        // 前 40% 冲到最亮，后 60% 迅速衰减：锋面锐利、尾巴干净
        float 峰值位置 = 0.4f;
        if (瓦解进度 < 峰值位置) {
            return 瓦解进度 / 峰值位置;
        }
        float 尾段 = (瓦解进度 - 峰值位置) / (1f - 峰值位置);
        float 剩余 = 1f - 尾段;
        return 剩余 * 剩余; // 平方衰减，尾部收得干净
    }

    /** 受击浮现的峰值不透明度。 */
    public static float 获取浮现不透明度() {
        return 浮现不透明度.get().floatValue();
    }

    /** 核心区之外再扩散几格白环（余波）。 */
    public static double 获取余波扩散格数() {
        return 余波扩散格数.get();
    }

    /** 多大的攻击体积（碰撞箱最大边长，方块）算占一格。 */
    public static double 获取每格攻击体积() {
        return 每格攻击体积.get();
    }

    /** 核心区最多覆盖多少格（防超大碰撞箱点满整面盾）。 */
    public static double 获取核心格数上限() {
        return 核心格数上限.get();
    }

    /**
     * 把"来袭物体有多大"换算成核心区覆盖的格数。
     *
     * <h3>为什么核心大小要由攻击体积决定</h3>
     * 固定角度的核心区会让箭矢与巨型史莱姆在盾上砸出一模一样的光斑，
     * 盾便只能表达"我被打了"，不能表达"我被<b>什么</b>打了"。改由体积驱动后，
     * 光斑大小本身成为可读信息：细小的箭只点亮命中那一格，庞然大物则糊上一片。
     *
     * <p>取碰撞箱的<b>最大边长</b>而非体积或对角线：护盾关心的是"迎面拍上来的
     * 那个面有多宽"，最大边长最接近这个直觉，且对细长物体（箭）不会因为长度
     * 而误判成大目标——箭的长边只有 0.5。</p>
     *
     * @param 碰撞箱最大边长 方块数；≤0（无实体来源，如爆炸/环境伤害）时按一格处理
     * @return 核心格数，至少 1（命中格总是要亮），至多 {@link #获取核心格数上限}
     */
    public static double 求核心格数(double 碰撞箱最大边长) {
        if (碰撞箱最大边长 <= 0.0) {
            return 1.0;
        }
        double 基准 = Math.max(0.05, 获取每格攻击体积());
        double 格数 = 碰撞箱最大边长 / 基准;
        return Math.max(1.0, Math.min(获取核心格数上限(), 格数));
    }

    /** 白环不透明度相对浮现峰值的比例。 */
    public static float 获取边缘现形比例() {
        return 边缘现形比例.get().floatValue();
    }

    /**
     * 按"是否处于冲击核心"求该单元受击浮现的峰值不透明度。
     *
     * <p>核心权重 1（正对命中点）取满 {@code impactAlpha}，权重 0（已在核心锥之外、
     * 只是被波及的白环）取 {@code impactAlpha × impactRingAlphaRatio}，中间线性过渡。</p>
     *
     * <p>与 {@link #求待机不透明度} 同理收敛在配置层：这条"蓝心浓、白环淡"的关系属于
     * 视觉数值模型，渲染器只负责按它给出的浓度画，不自行编造分档。</p>
     *
     * @param 核心权重 0~1，由命中方向与单元方向的夹角落在核心锥内的深度决定
     */
    public static float 求浮现峰值不透明度(float 核心权重) {
        float 峰值 = 获取浮现不透明度();
        float 边缘 = 峰值 * 获取边缘现形比例();
        float t = Math.max(0f, Math.min(1f, 核心权重));
        return 边缘 + (峰值 - 边缘) * t;
    }

    /** 浮现衰减时长（tick）。 */
    public static int 获取浮现持续时长() {
        return 浮现持续时长.get();
    }

    /** 冲击波扩散时长（tick）。 */
    public static int 获取冲击波扩散时长() {
        return 冲击波扩散时长.get();
    }

    /** 开盾现形波前扫过某处时该处的峰值不透明度。 */
    public static float 获取开盾扫过不透明度() {
        return 开盾扫过不透明度.get().floatValue();
    }

    /** 开盾现形波前从头顶扫到脚底的时长（tick）。 */
    public static int 获取开盾扫过时长() {
        return 开盾扫过时长.get();
    }

    /** 开盾现形波前的厚度（占护盾直径的比例）。 */
    public static float 获取开盾扫过厚度() {
        return 开盾扫过厚度.get().floatValue();
    }

    /**
     * 按"开盾后已过多少 tick"与"该单元在球面上的高度"求本帧该叠加的现形不透明度。
     *
     * <h3>模型：一条自上而下平移的光带</h3>
     * 把单元在球面上的高度记为 {@code 单元Y ∈ [-1, 1]}（+1 = 头顶正上方，-1 = 脚底正下方）。
     * 波前中心随时间从 {@code 1 + 厚度} 匀速降到 {@code -1 - 厚度}——两端各多走出一个厚度，
     * 是为了让光带<b>完整地进场与离场</b>：否则起始帧波带已有一半盖在头顶（看起来是"凭空亮起"
     * 而非"从上方扫入"），结束时也会在脚底残留半条亮带被硬生生截断。
     *
     * <p>某单元的亮度由它到波前中心的距离决定：正处波心最亮，到厚度边缘线性淡出到 0。
     * 于是每个单元各自经历"渐亮→最亮→渐隐"，整体合成一条柔和的光带扫过球面，
     * 扫完即彻底隐形——无需再叠一层全局衰减。</p>
     *
     * <p>为什么按高度而非"距球心的角度"分层：需求是"从头到脚"，这是<b>竖直方向</b>的推进，
     * 与观察者站在哪儿无关。用世界 Y 轴分层，任何角度看过去都是一致的自上而下，
     * 若改用视线相关的量，不同观察者会看到不同的扫过方向。</p>
     *
     * <p>与 {@link #求待机不透明度}、{@link #求浮现峰值不透明度} 一并收敛在配置层：
     * 护盾的三种"何时该看见"的规则同属一套视觉数值模型，不散落进渲染器。</p>
     *
     * @param 已过tick 开盾至今经过的 tick（可含帧内小数）
     * @param 单元Y    该单元中心方向的 Y 分量 [-1, 1]
     */
    public static float 求开盾扫过不透明度(float 已过tick, double 单元Y) {
        return 求开盾扫过不透明度(已过tick, 单元Y, -1f);
    }

    /**
     * 同上，但支持被受击<b>抢占</b>后的淡出。
     *
     * <h3>为什么开盾扫过要被受击打断</h3>
     * 两者都是"额外亮起"，但表达的是不同的事。若各播各的，一道自上而下的光带会与
     * 受击处的亮斑同时铺在球面上互相干扰——玩家分不清哪片是"盾刚开"、哪片是"这儿被打了"，
     * 而后者在战斗中显然更要紧。
     *
     * <p>做法不是立即掐断（那会突然少掉一片亮区，看起来像闪了一下），而是让整条光带
     * 在一小段时间内整体淡出，把画面交给受击表现。淡出时长取扫过总时长的三成：
     * 与扫过速度自动成比例，不需要额外的配置项，也不会出现"扫得很快却淡得很慢"的失配。</p>
     *
     * @param 中断已过tick 被抢占至今的时长；<b>负数 = 未被抢占</b>（照常播放）
     */
    public static float 求开盾扫过不透明度(float 已过tick, double 单元Y, float 中断已过tick) {
        int 时长 = Math.max(1, 获取开盾扫过时长());
        if (已过tick < 0f || 已过tick >= 时长) {
            return 0f;
        }

        // 抢占淡出：整条光带一起变淡，走完即完全交棒
        float 抢占系数 = 1f;
        if (中断已过tick >= 0f) {
            float 淡出时长 = Math.max(1f, 时长 * 0.3f);
            if (中断已过tick >= 淡出时长) {
                return 0f;
            }
            抢占系数 = 1f - (中断已过tick / 淡出时长);
        }
        float 厚度 = Math.max(0.02f, 获取开盾扫过厚度());

        // 波前中心：从头顶上方一个厚度处出发，走到脚底下方一个厚度处（完整进场与离场）
        float 进度 = 已过tick / 时长;
        double 波前Y = (1.0 + 厚度) - 进度 * (2.0 + 2.0 * 厚度);

        double 距离 = Math.abs(单元Y - 波前Y);
        if (距离 >= 厚度) {
            return 0f; // 波带还没到 / 已经过去
        }
        float 权重 = (float) (1.0 - 距离 / 厚度);
        return 获取开盾扫过不透明度() * 权重 * 抢占系数;
    }
}
