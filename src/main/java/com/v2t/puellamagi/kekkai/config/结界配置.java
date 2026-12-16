// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/config/结界配置.java

package com.v2t.puellamagi.kekkai.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 结界系统的可调数值。
 *
 * <h2>本文件与 {@code 结界常量} 的分界</h2>
 * 判据只有一条：<b>改了它会不会让已有存档读不回来</b>。
 * 会的（维度 ID、NBT 键）在 {@code 结界常量}；不会的（尺寸、时长、间距）在这里。
 *
 * <h2>为什么连"预推区块半径"这种技术参数也开成配置</h2>
 * 它不是美术偏好，而是<b>性能与无缝程度的权衡</b>：推得多则切换那一刻绝不露虚空，
 * 但一次性发出的区块包也多，弱网会卡；推得少则可能露一两帧。
 * 这个平衡点取决于服务器带宽与结界尺度，没有一个放之四海皆准的值，
 * 故必须让部署者能调——把它写死在代码里，等于强迫所有人接受开发机上的最优解。
 *
 * <p>翻译键格式: {@code config.puellamagi.kekkai.xxx}</p>
 */
public final class 结界配置 {

    private 结界配置() {
        throw new UnsupportedOperationException("配置类不可实例化");
    }

    public static final ModConfigSpec SPEC;

    // ==================== 几何 ====================

    private static final ModConfigSpec.DoubleValue 默认半边长;
    private static final ModConfigSpec.DoubleValue 最大半边长;
    private static final ModConfigSpec.BooleanValue 默认竖直循环;

    // ==================== 阶段时长 ====================

    private static final ModConfigSpec.IntValue 展开时长;
    private static final ModConfigSpec.IntValue 消散时长;
    private static final ModConfigSpec.IntValue 收束时长;
    private static final ModConfigSpec.IntValue 默认存续时长;

    // ==================== 结界维度的空间划分 ====================

    private static final ModConfigSpec.IntValue 格间距;
    private static final ModConfigSpec.IntValue 每行格数;
    private static final ModConfigSpec.IntValue 格基准Y;

    // ==================== 无缝传送 ====================

    private static final ModConfigSpec.IntValue 预推区块半径;
    private static final ModConfigSpec.IntValue 握手超时;
    private static final ModConfigSpec.BooleanValue 超时仍切换;

    // ==================== 侵蚀 ====================

    private static final ModConfigSpec.DoubleValue 侵蚀片边长;
    private static final ModConfigSpec.IntValue 侵蚀特征格数;

    // ==================== 正面门（门形态的尺寸） ====================

    private static final ModConfigSpec.DoubleValue 门宽;
    private static final ModConfigSpec.DoubleValue 门高;
    private static final ModConfigSpec.DoubleValue 门距;

    // ==================== 送出语义 ====================

    private static final ModConfigSpec.BooleanValue 送回入口点;

    // ==================== 视觉 ====================

    private static final ModConfigSpec.DoubleValue 窗口边缘亮度;
    private static final ModConfigSpec.BooleanValue 启用窗口透视;
    private static final ModConfigSpec.IntValue 最大渲染片数;
    private static final ModConfigSpec.DoubleValue 最大渲染距离;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        // ---------------- 几何 ----------------
        b.comment(
                "结界几何。",
                "结界本身没有形状——它是一整个维度，里面什么边界都没有。",
                "这里配的是「六张传送面围成的盒」的尺寸：它既是外侧看见的取景窗，",
                "也是内侧的循环周期。恒为轴对齐立方体，尺寸以半边长（中心到面的距离）表达。",
                "为什么不提供球形等选项：循环靠纯平移把出口接回入口，只有矩形面能闭合；",
                "曲面无法用一个平移向量拼回自身，接缝处会出现视觉与碰撞的错位。"
        ).push("geometry");

        默认半边长 = b
                .comment(
                        "未指定时的半边长（方块）；场地实际为其两倍见方。",
                        "取 24（即 48×48）：约等于一场小规模战斗的合理范围；",
                        "再小会让人一抬脚就跨过循环面，鬼打墙退化成原地打转，",
                        "而不是'走了很久又回到原处'那种被困住的感觉。"
                )
                .defineInRange("defaultHalfExtent", 24.0D, 4.0D, 512.0D);

        最大半边长 = b
                .comment(
                        "半边长上限（方块）。",
                        "存在上限的理由是它与 cellSpacing 耦合：外接半径一旦超过格间距的一半，",
                        "相邻两个结界的空间就会重叠，表现为'走着走着进了别人的结界'。",
                        "调大此值时必须同步调大 cellSpacing。"
                )
                .defineInRange("maxHalfExtent", 128.0D, 8.0D, 2048.0D);

        默认竖直循环 = b
                .comment(
                        "默认是否让上下两张面也参与循环。",
                        "false：只有四面墙循环，天与地保持真实——抬头是天空，往下能一直挖。",
                        "读作'被困在一片走不出去的旷野'。",
                        "true：六面闭合，向上飞会从下方冒出来。更超现实，但玩家永远够不到",
                        "天空与基岩，容易读作'我被塞进了一个盒子'，且飞行类玩法会持续触发穿越。",
                        "故默认 false，需要密闭盒的技能在展开时显式传 true。"
                )
                .define("defaultLoopVertical", false);

        b.pop();

        // ---------------- 阶段时长 ----------------
        b.comment(
                "各过渡阶段的时长（tick，20 tick = 1 秒）。",
                "闭合阶段不在此列：它没有固定时长，由展开者主动收束或业务条件结束。"
        ).push("phase");

        展开时长 = b
                .comment(
                        "展开中的时长——外侧能窥见内部、且允许被卷入的<b>唯一</b>窗口。",
                        "",
                        "这个值同时决定<b>两件事</b>，取值时必须一起考虑：",
                        "  ① 窥视窗口存在多久（之后进入消散再闭合，外侧就再也看不见）",
                        "  ② 侵蚀开到多少——进度是 已过tick/本值，故值越大，同一时刻开的片越少",
                        "",
                        "取 400（20 秒）。为什么不是更短：结界盒的半边长默认 24，",
                        "而<b>站在盒内看不见窗口</b>——窗口面法向朝外，只有走到盒外才可见",
                        "（见 传送面渲染器#求可见片）。施法者本人在正中央，要先跑出 24 格",
                        "才能回头看见自己开的结界，冲刺也要 4~5 秒；若时长只有 2 秒，",
                        "人还没出盒子结界就已闭合，观感上等于「窗口从不存在」。",
                        "",
                        "换句话说这个下限不是美术偏好，而是被几何尺寸推出来的：",
                        "半边长越大，本值就该越大，否则自己永远看不到自己的结界。"
                )
                .defineInRange("unfoldingTicks", 400, 1, 20 * 60);

        消散时长 = b
                .comment(
                        "消散中的时长——外侧那扇窗以不规则方式褪去的过程。",
                        "此阶段已<b>不能再进入</b>，纯视觉。"
                )
                .defineInRange("dissolvingTicks", 30, 1, 20 * 60);

        收束时长 = b
                .comment("收束中的时长——结界解除、内部人员被送回的过程。")
                .defineInRange("collapsingTicks", 30, 1, 20 * 60);

        默认存续时长 = b
                .comment(
                        "默认收束判据里「持续时间」那一条的取值（tick）。",
                        "",
                        "闭合阶段本身没有时长（见上面的说明），何时收束由展开者的判据决定。",
                        "而调用方没给判据时必须有一个兜底——否则那个结界会永久停在闭合，",
                        "它占的那一格也永远不会被回收。这个值就是那个兜底。",
                        "",
                        "取 6000（5 分钟）：足够打完一场架，又不至于让一次误操作留下的结界",
                        "在存档里待到下次重启。",
                        "",
                        "注意这只是<b>默认值</b>。技能层应当显式传入自己的判据",
                        "（持续时间 / 资源消耗 / 存活状态的任意组合），那时本值不参与。"
                )
                .defineInRange("defaultLifetimeTicks", 6000, 20, 20 * 60 * 60);

        b.pop();

        // ---------------- 空间划分 ----------------
        b.comment(
                "结界维度内部的格子划分。",
                "全模组只有一个结界维度，每个结界实例占据其中一格（cell）。"
        ).push("allocation");

        格间距 = b
                .comment(
                        "相邻格中心的间距（方块）。",
                        "必须 > 最大尺度的两倍，否则两个满尺寸结界会互相渗透。",
                        "取 4096：远大于任何合理结界尺度，且是 256 区块的整数倍，",
                        "使每个 cell 的区块坐标边界对齐，调试时肉眼可算。",
                        "空间是免费的（结界维度是空维度，未访问的区块不占存储），故不必吝啬。"
                )
                .defineInRange("cellSpacing", 4096, 512, 1_000_000);

        每行格数 = b
                .comment(
                        "每行排多少格后换行（格子在 XZ 平面上排成方阵）。",
                        "只影响格号→坐标的映射方式，不影响容量：格号是 long，用不完。",
                        "取 64 是为了让坐标绝对值别太快膨胀——离原点极远处的浮点坐标",
                        "精度会下降，在 double 下虽仍安全，但没有理由主动往那边跑。"
                )
                .defineInRange("cellsPerRow", 64, 1, 4096);

        格基准Y = b
                .comment(
                        "格中心的 Y 坐标。",
                        "所有格共用同一个 Y：结界维度是平的空维度，纵向分层没有收益，",
                        "反而会让'哪一层'成为额外的出错维度。",
                        "取 64 是习惯上的地面高度，便于用原版命令直接观察调试。"
                )
                .defineInRange("cellBaseY", 64, -2032, 2016);

        b.pop();

        // ---------------- 无缝传送 ----------------
        b.comment(
                "无缝维度切换。",
                "本系统绝不使用原版 respawn 流程（那会重建客户端世界并弹出加载屏），",
                "而是：预推目标区块 → 客户端回报就绪 → 服务端切换。以下是这套握手的参数。"
        ).push("teleport");

        预推区块半径 = b
                .comment(
                        "切换前预先推给客户端的区块半径。",
                        "取 3（7×7 区块）：切换瞬间玩家视野内最近的一圈地形已就位，",
                        "远处由常规区块追踪补齐——远处晚一两秒到达只是雾里渐显，不破坏无缝；",
                        "而脚下缺一格就会直接掉进虚空。",
                        "调大更保险但切换前的网络突发流量线性增长。"
                )
                .defineInRange("preloadChunkRadius", 3, 0, 16);

        握手超时 = b
                .comment(
                        "等待客户端回报'区块已就绪'的超时（tick）。",
                        "超时后的行为见 proceedOnTimeout。"
                )
                .defineInRange("handshakeTimeoutTicks", 100, 20, 20 * 60);

        超时仍切换 = b
                .comment(
                        "握手超时后是否仍然强行切换。",
                        "true：可能看到一两帧虚空，但结界一定生效。",
                        "false：切换被放弃，玩家留在原地——对'必定命中'的技能来说这是更糟的失败，",
                        "因为技能资源已经消耗、动画已经播完，人却没进去。",
                        "故默认 true：宁可掉一帧画面，不要出现规则层面的不一致。"
                )
                .define("proceedOnTimeout", true);

        b.pop();

        // ---------------- 侵蚀 ----------------
        b.comment(
                "结界维度「侵蚀」进宿主世界的观感参数。",
                "",
                "注意：这里配的不是特效，而是几何。侵蚀的做法是把窗口的六张大面",
                "切成小片，按平滑噪声给每片一个开启阈值，随展开进度逐片开启。",
                "开着的片是透视的传送面，透过去就是结界维度自己的地面与天空；",
                "没开的片则完全不存在。于是两个世界犬牙交错——这就是侵蚀。",
                "",
                "因此这两个值同时影响画面与判定（一片不存在则既看不见也走不进去），",
                "而这正是想要的：不存在两套需要保持同步的规则。"
        ).push("erosion");

        侵蚀片边长 = b
                .comment(
                        "每片的边长（方块）。决定侵蚀边缘的细腻程度。",
                        "取 3：48 见方的结界每面切成 16×16 片，边缘的锯齿约等于三格，",
                        "肉眼读作'不规则的斑块边界'而非'方格'。",
                        "调小更细腻，但面数按平方增长，而每 tick 都要拿它们做线段求交，",
                        "故 面组装器 内部另有每轴片数上限兜底（见其 每轴最大片数）。"
                )
                .defineInRange("shardSize", 3.0D, 0.5D, 64.0D);

        侵蚀特征格数 = b
                .comment(
                        "多少片构成一个斑块（噪声的粗格间距）。",
                        "取 4：斑块直径约 4 片，即十几格——大到能读出'一片区域被吞掉了'，",
                        "又小到一面墙上能同时有好几处在渗透。",
                        "设为 1 会退化成逐片独立随机，也就是椒盐噪点：开与关的片彼此孤立地交错，",
                        "观感像坏掉的马赛克，读不出'某块区域正在被侵蚀'。仅调试对比时才这么设。"
                )
                .defineInRange("erosionFeatureCells", 4, 1, 32);

        b.pop();

        // ---------------- 送出语义 ----------------
        b.comment(
                "「从结界里出来时落在哪」这一条规则。",
                "它没有客观正确答案，取决于结界在玩法里被读作什么，故必须可配。"
        ).push("exit");

        送回入口点 = b
                .comment(
                        "true（默认）：无论在结界里走了多远，出来时都回到<b>被卷入那一刻</b>的位置。",
                        "把结界读作「另一处战场」——它是被召唤出来的独立空间，",
                        "里面的方位与外面无关，打完了人回到原地。这与「领域展开」类技能的",
                        "预期一致：施法者不会因为在领域里追了一路，出来就落到几十格之外。",
                        "",
                        "false：出来时的位置 = 结界内位置按坐标系反向映射回宿主。",
                        "把结界读作「同一片空间的另一种面貌」——在里面向北走三十格，",
                        "出来就在入口以北三十格。这是传送门式的语义，空间连续性更强，",
                        "但代价是人可能落进墙里或悬在空中（宿主那边的地形与结界侧无关），",
                        "而结界维度是平坦的，几乎必然对不上。",
                        "",
                        "默认 true 正是因为这个代价：连续性带来的收益是抽象的，",
                        "而卡进方块是具体且立刻可见的故障。"
                )
                .define("returnToEntryPoint", true);

        b.pop();

        // ---------------- 视觉 ----------------
        b.comment(
                "纯表现参数（不影响任何判定）。",
                "这一节刻意很短：侵蚀的形状、消散的不规则都由 erosion 那组几何参数决定，",
                "不需要额外的特效参数去伪造。"
        ).push("visual");

        窗口边缘亮度 = b
                .comment(
                        "窗口面边缘的自发光强度倍率。",
                        "给正在渗透的片描一圈微光，让人读出'这里正在被撕开'而非'那边贴了张图'。",
                        "0 = 完全不描边（两个世界硬边相接，最朴素也最容易看成贴图）。"
                )
                .defineInRange("windowEdgeGlow", 1.6D, 0.0D, 8.0D);

        启用窗口透视 = b
                .comment(
                        "是否透过窗口面渲染另一个世界（离屏缓冲 + 按屏幕坐标合成）。",
                        "",
                        "这是「侵蚀」唯一的可见来源：关掉它，窗口面依然存在、依然能穿过去，",
                        "但看过去是本地风景，于是外面的人完全看不出那块空间有任何异常。",
                        "换句话说 false 时结界在观感上是隐形的——逻辑全对，就是看不见。",
                        "",
                        "代价：每个可见结界要多渲染一遍那个维度（不是每片，见 传送面渲染器）。",
                        "同屏两三个结界时相当于两三倍世界渲染开销，机器吃力就关掉它。",
                        "",
                        "保留这个开关是为了让'看得见'与'走得进'彼此独立：一旦画面出问题，",
                        "关掉即可让几何与判定（窗口、鬼打墙、无缝切换）继续工作，而不是整套不可用。"
                )
                .define("enableWindowSeeThrough", true);

        最大渲染片数 = b
                .comment(
                        "一帧最多合成多少片窗口。",
                        "",
                        "注意这个数<b>不再</b>与世界渲染次数挂钩：同一结界的全部片共用一次",
                        "离屏渲染（它们的平移量相同，见 结界窗口缓冲），故每片只是一次四边形绘制，",
                        "开销可以忽略。真正决定开销的是<b>同屏可见的结界个数</b>。",
                        "",
                        "取 64：留这个上限只为防止极端参数（片边长极小 + 结界极大）下",
                         "生成上万片而拖慢顶点上传。",
                        "设为 0 等价于关闭透视（但仍会算面集，故要真关请用 enableWindowSeeThrough）。"
                )
                .defineInRange("maxRenderedPatches", 64, 0, 4096);

        最大渲染距离 = b
                .comment(
                        "超过这个距离（方块）的片不再穿透渲染。",
                        "与游戏视距无关的独立上限：结界可以很大，但「能看进去多远」是表现问题。",
                        "取 128：更远处那一片的开口不足一个像素。"
                )
                .defineInRange("maxRenderDistance", 128.0D, 16.0D, 512.0D);

        b.pop();

        // ---------------- 正面门 ----------------
        b.comment(
                "「正面门」入口形态的尺寸（见 正面门形态）。",
                "",
                "这三个值决定的是<b>一道门长什么样</b>，与结界内部的大小（半边长）无关：",
                "门只是入口，穿过去之后的空间仍由 halfExtent 决定。",
                "把它们与几何区分开，是因为改门的尺寸不该影响内部空间，反之亦然。"
        ).push("door");

        门宽 = b
                .comment(
                        "门的宽度（方块）。",
                        "取 3：玩家碰撞箱宽 0.6，三格宽足以让人不必对准中心就能走进去。",
                        "更窄会出现「明明看见门却擦着边走过去了」——那种失败最令人困惑，",
                        "因为玩家会以为是判定坏了，而不是自己偏了半格。"
                )
                .defineInRange("doorWidth", 3.0D, 1.0D, 32.0D);

        门高 = b
                .comment(
                        "门的高度（方块）。",
                        "取 3：玩家眼高约 1.62，站着走过去时视线在门的中段，",
                        "能看见门里的景象占满视野上下——2 格高时视线贴着门楣，观感像钻洞。"
                )
                .defineInRange("doorHeight", 3.0D, 1.0D, 32.0D);

        门距 = b
                .comment(
                        "门立在施法者前方多远（方块）。",
                        "",
                        "取 2.5，这个值有明确的下限与上限：",
                        "  下限——必须大于玩家碰撞箱半径（0.3）加上一点余量，",
                        "        否则门生成的那一刻就已经与人重叠，会被判定为「立刻穿过」，",
                        "        表现为技能一放人就没了，完全没有「看见门再走进去」的过程。",
                        "  上限——太远则门小得看不清，也失去「面前打开一道口」的压迫感。",
                        "",
                        "2.5 格约等于两步的距离：门开在眼前，走两步进去。"
                )
                .defineInRange("doorDistance", 2.5D, 1.0D, 16.0D);

        b.pop();

        SPEC = b.build();
    }

    // ==================== 读取接口 ====================
    //
    // 一律通过方法读取，不把 ModConfigSpec.XxxValue 暴露出去：
    // 那些类型属于 Forge 配置框架，泄漏到业务代码里会让本系统与配置实现绑死，
    // 也让"这个值有没有被夹紧/换算"这类逻辑无处安放（例如下面的 求尺度上限）。

    public static double 获取默认半边长() {
        return 默认半边长.get();
    }

    public static boolean 是否默认竖直循环() {
        return 默认竖直循环.get();
    }

    /**
     * 允许的半边长上限——已把「格间距必须容得下两个相邻结界」这一硬约束算进去。
     *
     * <p>配置里的 {@code maxHalfExtent} 只是玩家的意愿，真正的上限还受
     * {@code cellSpacing} 限制。若只读 {@code maxHalfExtent}，玩家把它调大却忘了调格间距，
     * 症状是"走着走着进了别人的结界"——跨实例污染极难归因。
     * 故在这里就把两者取小，把不一致挡在源头。</p>
     */
    public static double 求半边长上限() {
        // 外接半径最坏情况是 半边长 × √3（立方体对角），两个相邻结界各占一半间距，
        // 再留 1/4 余量给"结界内容溢出"（例如内部特效、被击飞的实体）。
        double 间距允许 = 获取格间距() / (2.0D * Math.sqrt(3.0D)) * 0.75D;
        return Math.min(最大半边长.get(), 间距允许);
    }

    /**
     * 把任意请求半边长夹进合法区间。
     *
     * <p>技能层展开时直接传它算出来的值即可，不必自己判上限——校验逻辑只该有一处。
     * {@code <= 0} 回落到默认值而不是抛异常：零半边长会让六张面重合于一点，
     * 那是一个"进去立刻被弹出"的退化结界，比默认尺寸难排查得多。</p>
     */
    public static double 夹紧半边长(double 请求半边长) {
        double 上限 = 求半边长上限();
        if (请求半边长 <= 0.0D) {
            return Math.min(获取默认半边长(), 上限);
        }
        return Math.max(1.0D, Math.min(上限, 请求半边长));
    }

    public static int 获取展开时长() {
        return 展开时长.get();
    }

    public static int 获取消散时长() {
        return 消散时长.get();
    }

    public static int 获取收束时长() {
        return 收束时长.get();
    }

    /**
     * 默认收束判据里「持续时间」那一条的取值。
     *
     * <p>现读配置而不缓存：判据在展开那一刻由 {@code 收束判据#默认()} 构造，
     * 之后跟着实例进存档。若这里缓存成静态字段，改配置要重启才生效，
     * 而这个值正是要反复调的那种。</p>
     */
    public static int 获取默认存续时长() {
        return 默认存续时长.get();
    }

    /**
     * 门的宽 / 高 / 距。
     *
     * <p>三个都由 {@code 正面门形态} 现读，而不是在形态里存成字段：
     * 形态是单例（见 {@code I入口形态} 的纯函数约定），存字段会让改配置
     * 必须重启才生效，而这三个值正是要反复试着调的那种。</p>
     */
    public static double 获取门宽() {
        return 门宽.get();
    }

    public static double 获取门高() {
        return 门高.get();
    }

    public static double 获取门距() {
        return 门距.get();
    }

    public static int 获取格间距() {
        return 格间距.get();
    }

    public static int 获取每行格数() {
        return 每行格数.get();
    }

    public static int 获取格基准Y() {
        return 格基准Y.get();
    }

    public static int 获取预推区块半径() {
        return 预推区块半径.get();
    }

    public static int 获取握手超时() {
        return 握手超时.get();
    }

    public static boolean 是否超时仍切换() {
        return 超时仍切换.get();
    }

    public static double 获取侵蚀片边长() {
        return 侵蚀片边长.get();
    }

    public static int 获取侵蚀特征格数() {
        return 侵蚀特征格数.get();
    }

    public static double 获取窗口边缘亮度() {
        return 窗口边缘亮度.get();
    }

    /**
     * 是否透过窗口面渲染另一个世界。
     *
     * <p>关闭时窗口面仍然<b>存在</b>——能穿过去、能挡住移动、判定一切照旧，
     * 只是看不见对面。渲染与判定共用同一份面集这一点没有被破坏，
     * 被关掉的仅仅是"把对面画出来"这一个表现步骤。</p>
     */
    /**
     * 出结界时是否回到入口点。
     *
     * <p>这是「送出」这件事的唯一语义来源。放在配置而不是让调用方各自决定，
     * 是因为主动离开、越界送出、结界收束三条路径必须给出<b>同一个</b>答案——
     * 否则同一个结界里，走出去与被收束送出会落在不同地方。</p>
     */
    public static boolean 是否送回入口点() {
        return 送回入口点.get();
    }

    public static int 获取最大渲染片数() {
        return 最大渲染片数.get();
    }

    public static double 获取最大渲染距离() {
        return 最大渲染距离.get();
    }

    public static boolean 是否启用窗口透视() {
        return 启用窗口透视.get();
    }
}
