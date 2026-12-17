// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/结界常量.java

package com.v2t.puellamagi.kekkai;

import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * 结界系统的<b>不可配置</b>常量——标识符与协议量。
 *
 * <h2>为什么这些不放进配置文件</h2>
 * 判据只有一条：<b>改动它会不会让已有存档读不回来</b>。
 * 维度 ID、SavedData 名、NBT 键都属于"一旦发布就冻结"的东西，
 * 把它们暴露成配置项等于邀请玩家把自己的存档改坏。
 *
 * <p>反过来，半径、时长、cell 间距这些<b>调参数</b>一律在
 * {@code 结界配置} 里，本类不得出现。若发现某个量既想在这里放、
 * 又想让人调，说明它其实是配置项。</p>
 */
public final class 结界常量 {

    private 结界常量() {
        throw new UnsupportedOperationException("常量类不可实例化");
    }

    // ==================== 维度 ====================

    /**
     * 结界维度的 ID。
     *
     * <p><b>全模组只有这一个结界维度</b>，所有结界实例共享它，各自占据其中一块 cell
     * （见 {@code 结界区域分配器}）。</p>
     *
     * <p>为什么不是"每个结界一个维度"：Forge/原版的运行时动态维度注册在 1.20.1 上
     * 既要改 {@code MinecraftServer#levels} 又要给客户端补注册表同步，
     * 且每个维度都带一整套区块存储与实体管理器的开销。
     * 结界是<b>频繁开合的临时空间</b>，用一个大维度切格子远比动态建维度稳。</p>
     */
    public static final ResourceLocation 结界维度ID = 资源工具.本mod("kekkai");

    /** 结界维度的 {@link ResourceKey}，用于 {@code MinecraftServer#getLevel}。 */
    public static final ResourceKey<Level> 结界维度 =
            ResourceKey.create(Registries.DIMENSION, 结界维度ID);

    // ==================== 持久化 ====================

    /** SavedData 文件名（{@code save/data/puellamagi_kekkai.dat}）。 */
    public static final String 世界数据名 = "puellamagi_kekkai";

    // ---- NBT 键：改名即等于弃档，故集中在此一处 ----

    public static final String NBT_结界表 = "Kekkai";
    public static final String NBT_下一格 = "NextCell";

    /**
     * 空间表（每块地方的格号、维度、款式、朝向、盒尺寸、退出状态）的列表键。
     *
     * <p>与 {@link #NBT_结界表} 并列存在同一个 SavedData 里，而不是另开文件：
     * 两者必须<b>同时</b>保存成功，否则会出现「结界还在但不知道它长什么样」
     * 或反之。同一份 NBT 天然保证这一点（见 {@code 结界空间册} 的持久化说明）。</p>
     *
     * <p>键名从旧的 {@code "Cells"} 换成 {@code "Spaces"}，因为条目结构已经不同
     * （多了维度、盒尺寸、退出状态）。<b>刻意不兼容旧键</b>：若沿用 {@code "Cells"}，
     * 老存档会被按新结构读，缺失的字段静默取默认值——半边长读成 0、维度读成空，
     * 于是那些地方的循环面收缩到一个点。换个键名让老数据直接读不到，
     * 表现为「那些结界不存在了」，比一堆几何全错的空间容易理解得多。</p>
     */
    public static final String NBT_空间表 = "Spaces";

    /** 条目：这块地方用哪个模板。 */
    public static final String NBT_模板 = "Template";

    /**
     * 驻留指针（拥有者 + 模板 → 格号）的列表键。
     *
     * <p>只有 {@code 结界重置策略.保留状态} 的款式会在这里留下条目。
     * 与空间表同放一份 NBT，理由相同：两种记账（「这块地方长什么样」与
     * 「这块地方属于谁」）若分开保存，半状态会让同一块地方被判给两个人。</p>
     *
     * <p>注意它<b>只存格号</b>，不再存退出位置——退出状态已经跟着
     * {@code 结界空间} 走了。一块地方的状态归那块地方自己，
     * 而这里只回答"谁的"。</p>
     */
    public static final String NBT_驻留册 = "Persistent";

    /**
     * 空间条目：上次退出位置是否已记录。
     *
     * <p>需要一个显式的存在标志，而不是拿某个坐标值当哨兵：结界维度里
     * {@code (0,0,0)} 是<b>合法且常见</b>的位置（格 0 的中心附近），
     * 用它表示「没记录」会让第一格的主人永远被当成新人。</p>
     */
    public static final String NBT_有退出位置 = "HasExit";

    public static final String NBT_退出X = "ExitX";
    public static final String NBT_退出Y = "ExitY";
    public static final String NBT_退出Z = "ExitZ";

    /** 驻留条目：上次退出时的水平视角，回来时照原样摆好。 */
    public static final String NBT_退出朝向 = "ExitYaw";

    /** 格册条目：内容的正面朝哪（水平方向的序列化名）。 */
    public static final String NBT_朝向 = "Facing";
    public static final String NBT_ID = "Id";
    public static final String NBT_拥有者 = "Owner";
    public static final String NBT_宿主维度 = "HostDim";

    /**
     * 这个结界的内部住在哪个维度。
     *
     * <p><b>旧存档没有这个键</b>，读到缺失时回落为 {@link #结界维度}——那是本 mod
     * 长期以来唯一的结界维度，故回落必定正确。写成显式回落而不是"缺失即报废"，
     * 是因为报废会让老存档里正在进行的结界凭空消失，连里面的人都送不回来。</p>
     *
     * <p>存进结界自身而不是每次读常量：结界维度将来不止一个（例如按款式分维度、
     * 或按世界组分维度），而一个结界<b>住在哪</b>是它出生那一刻定下的事实。
     * 若靠读常量推断，新增第二个维度的当天，所有老结界的窗口都会指向新常量所指的
     * 那个维度——症状是"透视里看到的是别人的地形，而走进去到的是正确的地方"。</p>
     */
    public static final String NBT_结界维度 = "KekkaiDim";
    public static final String NBT_宿主中心X = "HostX";
    public static final String NBT_宿主中心Y = "HostY";
    public static final String NBT_宿主中心Z = "HostZ";
    public static final String NBT_格号 = "Cell";

    /**
     * 结界立方体的<b>半边长</b>（中心到面的距离），而非全边长。
     *
     * <p>键名刻意带 Half：这个量要拿去算六张 {@code 传送面} 的位置，
     * 半边长与全边长搞混会让所有面偏离 2 倍——而这种错误在游戏里
     * 表现为"窗口比预期大一圈且鬼打墙周期不对"，很难一眼看出是单位问题。</p>
     */
    public static final String NBT_半边长 = "HalfExtent";

    /**
     * 竖直方向是否也循环（即上下两张面是否参与鬼打墙）。
     *
     * <p>存下来而不是每次由配置现读：同一存档里可以并存"封顶的"与"上下无限的"
     * 两种结界，若现读配置，改配置会把已存在结界的天花板凭空拆掉，
     * 里面的人直接掉出循环范围。</p>
     */
    public static final String NBT_竖直循环 = "LoopVertical";

    public static final String NBT_阶段 = "Phase";
    public static final String NBT_阶段起始 = "PhaseStart";
    public static final String NBT_成员表 = "Members";
    public static final String NBT_归还维度 = "ReturnDim";
    public static final String NBT_归还X = "ReturnX";
    public static final String NBT_归还Y = "ReturnY";
    public static final String NBT_归还Z = "ReturnZ";

    // ---- 收束判据 ----

    /**
     * 实例条目：这次展开<b>开始</b>的时刻。
     *
     * <p>与 {@link #NBT_阶段起始} 是两回事：后者每换一个阶段就被重置，
     * 而"这个结界已经活了多久"必须跨阶段累计。用阶段起始去算存续时间的话，
     * 每次阶段推进都会把计时清零——症状是"设了 5 分钟却永远不收束"。</p>
     */
    public static final String NBT_创建时刻 = "BornAt";

    /** 实例条目：收束判据（这次展开在什么条件下自动收束）。 */
    public static final String NBT_收束判据 = "CollapseWhen";

    /** 判据条目：条件列表。 */
    public static final String NBT_条件表 = "Conditions";

    /** 判据条目：需要满足其中几条才收束。 */
    public static final String NBT_所需满足数 = "Threshold";

    /**
     * 条件条目：这一条是哪种条件。
     *
     * <p>存类型 ID 而不是列表下标或枚举序号：条件种类是<b>可注册扩展</b>的
     * （见 {@code 收束条件注册表}），下标与序号都会随注册顺序变动，
     * 于是读档后"持续时间"可能被读成"展开者离线"。</p>
     */
    public static final String NBT_条件类型 = "Type";

    /** 持续时间条件的参数：存续上限（tick）。 */
    public static final String NBT_存续上限 = "LifetimeTicks";

    // ==================== 维度形体 ====================
    //
    // 这两个值必须与 data/puellamagi/dimension_type/kekkai.json 里的
    // min_y 与 height <b>完全一致</b>。
    //
    // 为什么要在代码里再写一遍：自定义区块生成器必须实现 getMinY 与 getGenDepth，
    // 而那两个方法<b>没有</b>途径读到维度类型（ChunkGenerator 拿不到 DimensionType）。
    // 不一致的后果是生成器往维度范围之外写方块——那会在区块存取时抛异常，
    // 或者高度图与实际地形错开，表现为刷怪与光照乱掉。
    //
    // 放在常量类而非配置类，正是因为它<b>不可自由调整</b>：改它必须同步改 JSON，
    // 而 JSON 一改，已生成的区块高度就与新范围不符（等同弃档）。

    /** 结界维度的最低可建 Y。对应 kekkai.json 的 {@code min_y}。 */
    public static final int 维度最低Y = -64;

    /** 结界维度的可建高度。对应 kekkai.json 的 {@code height}。 */
    public static final int 维度高度 = 384;

    // ==================== 协议 ====================

    /**
     * 穿越上报的起点允许离玩家多远（<b>平方</b>值，格²）。
     *
     * <h3>为什么需要这个阈值</h3>
     * 穿越判定已改为客户端当帧自行完成、事后上报给服务端校验
     * （理由见 {@code 穿越上报包} 类注释）。服务端必须确认那条线段
     * 确实是"这个玩家从自己脚下走出来的"，否则任何人都能上报一条
     * 几千格外的线段去穿一张远处的面。
     *
     * <h3>为什么给到 8 格而不是卡死</h3>
     * 客户端与服务端的位置<b>本来就不一致</b>，差着一个 RTT 的移动量：
     * 200ms 延迟下疾跑约 1.5 格，鞘翅可达 8 格以上。卡太紧的后果不是安全，
     * 而是"网络一抖就走不进结界"，且表现为偶发失败，极难归因。
     *
     * <p>放宽到 8 格并不放宽<b>能力</b>：即使伪造成功，最远也只是
     * 从 8 格外穿一张本就在身边的面——与自己走过去等价。真正的约束
     * 来自另一道校验（服务端自己重跑求交），这一条只是排除远程伪造。</p>
     *
     * <p>存平方值是为了让校验处直接用 {@code distanceToSqr} 比较，
     * 省掉每次开平方；写成常量而非配置，是因为它是<b>协议容差</b>
     * 而不是玩法参数——调它不会改变任何观感，只会改变作弊难度。</p>
     */
    public static final double 穿越上报最大偏差平方 = 8.0D * 8.0D;

    /**
     * 单帧眼位位移超过多少就<b>不判穿越</b>（<b>平方</b>值，格²）。
     *
     * <h3>它挡住的是什么</h3>
     * 传送、重生、断线重连、跨维度切换都会让眼位在<b>一帧之内</b>跳很远。
     * 那种跳变不是"走过去"，而是坐标被直接改写。若拿它当线段去求交，
     * 一条横跨几千格的线几乎必然穿过某张面——症状是"刚传送落地就被卷进结界"，
     * 而且因为它每次都发生在别的功能刚执行完之后，极容易归错因。
     *
     * <h3>为什么 40 格这个量级</h3>
     * 原版任何<b>连续</b>移动方式的单帧位移都远小于它：60fps 下疾跑约 0.09 格，
     * 鞘翅俯冲极速约 1.7 格，末影珍珠落地是一次瞬移（正是要挡的那类）。
     * 取 40 留出了极宽的余量，即使在 5fps 的卡顿帧也不会误挡真实移动。
     *
     * <p>与 {@link #穿越上报最大偏差平方} 同样存平方值、同样写成常量而非配置：
     * 它是<b>判据的健全性下限</b>，不是可供调节的玩法参数。IP 在
     * {@code ClientTeleportationManager#tryTeleport} 里用的是同一条保护
     * （{@code distanceToSqr > 1600}，即 40 格），此处取值与它一致。</p>
     */
    public static final double 单帧位移上限平方 = 40.0D * 40.0D;

    /**
     * 穿越判定的<b>提前量</b>（格）：把本帧的判定终点沿移动方向再推出这么远。
     *
     * <h3>为什么必须提前，而不是"眼睛正好过线"才算</h3>
     * 入口面是一张<b>厚度为零</b>的四边形。而 OpenGL 的近平面在 0.05 格处，
     * 任何比它更近的几何都会被<b>裁掉</b>。于是眼睛距离面不足 0.05 格的那一帧：
     * 面已经不画了，而世界还没切 —— 那一小片区域直接露出宿主世界的地形。
     *
     * <p>这正是「前方闪一瞬间，闪的是 A 世界的方块」的成因。它与穿越的判定
     * 时机无关（判定已经精确到帧了），纯粹是<b>零厚度平面 + 近平面裁剪</b>
     * 这个组合的固有问题，所有传送门类实现都要处理。</p>
     *
     * <p>取值只需大于近平面距离。给到 0.2 格是为了留出余量：高速移动时
     * 一帧的位移可达数格，判定点落在"刚过线"还是"过线 0.06 格"是不可控的，
     * 而提前量本身的代价只是让穿越早发生几毫秒——那是察觉不到的。</p>
     *
     * <h3>为什么它同时也是"落点提前量"</h3>
     * 判定终点被推远了，映射后的落点自然也前移同样的距离。这不是副作用而是
     * <b>想要的</b>：人进去之后本就该继续沿原方向走，前移 0.2 格与"多走了一帧"
     * 无从区分。反过来若只推判定点、落点仍用原终点，人会落在紧贴面的位置，
     * 下一帧又可能被反向的面判定为穿越。
     */
    public static final double 穿越提前量 = 0.2D;

    /**
     * 一个"确认收齐区块"的握手序号上限之外的哨兵值，表示<b>无待处理切换</b>。
     *
     * <p>无缝切换是三步握手：服务端推区块 → 客户端回报就绪 → 服务端切指针。
     * 客户端需要一个值表达"我现在没在等任何切换"，用 {@code -1} 而不是 0：
     * 序号从 0 开始递增，用 0 当哨兵会让第一次切换被误判为"没有切换"。</p>
     */
    public static final int 无待处理切换 = -1;
}
