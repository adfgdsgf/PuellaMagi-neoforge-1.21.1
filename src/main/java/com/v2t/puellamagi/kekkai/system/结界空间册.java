// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/system/结界空间册.java

package com.v2t.puellamagi.kekkai.system;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.kekkai.api.结界模板;
import com.v2t.puellamagi.kekkai.content.结界模板注册表;
import com.v2t.puellamagi.kekkai.结界常量;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「结界维度里有哪些地方，各自长什么样」——{@link 结界空间} 的<b>唯一</b>存放处。
 *
 * <h2>它取代了两张旧表</h2>
 * <ul>
 *   <li>旧 {@code 结界格册}：{@code 格号 → 模板+朝向}，为区块生成器而存在</li>
 *   <li>旧 {@code 结界世界数据.驻留册}：{@code (拥有者,款式) → 格号+退出状态}，为驻留款而存在</li>
 * </ul>
 *
 * <p>两者描述的其实是<b>同一批地方</b>的不同侧面，只因用途不同被拆成了两张表，
 * 于是"这一格是什么"有两个答主，而它们只在驻留款上有交集——那正是最容易
 * 出现不一致的地方。合成一张之后，{@link #主表} 是真相，
 * {@link #驻留索引} 退化为一条<b>指针</b>（见其注释）。</p>
 *
 * <h2>为什么仍然是静态状态</h2>
 * 这一条完全继承自旧格册，且理由未变：{@code ChunkGenerator} 的接口<b>不给</b>
 * 任何服务器引用，而它必须能凭格号查到"这一格该长什么样"。静态表满足这一点。
 *
 * <p>持久化则委托给 {@code 结界世界数据}——它是结界系统唯一的 SavedData，
 * 多开一个文件只会多一处要记得保存的地方。真相仍只有本表一份，NBT 只是它的形式。</p>
 *
 * <h2>为什么必须是 ConcurrentHashMap</h2>
 * 硬需求而非保险：写在主线程（展开时开辟新空间），读在<b>区块生成的工作线程</b>上，
 * 两者确实并发。普通 HashMap 在这种模式下可能读到损坏的桶结构而死循环。
 *
 * <h2>条目只增不删（除 reset）</h2>
 * 已生成的地形是永久事实，描述它的记录必须同样永久。删掉记录不会让地形消失，
 * 只会让后续补生成的区块（视距变大、区块文件重建）按兜底款式长出来，
 * 于是同一片地里出现两种风格的接缝——一道无法解释、也无法自愈的痕迹。
 *
 * <p>唯一的例外是 {@link #弃用驻留}：它<b>只摘驻留指针</b>，空间本体留在表里，
 * 正是为了保住上面这条不变式。</p>
 *
 * <p>单人游戏「退出存档再进另一个」是同一个进程，故必须在关服时 {@link #清空}，
 * 否则上一局的空间描述会污染新存档。</p>
 */
public final class 结界空间册 {

    private 结界空间册() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 格号 → 空间（<b>唯一真相</b>）。
     *
     * <p>键只用格号而不含维度：格号来自 {@code 结界世界数据} 的<b>单一</b>
     * 单调计数器，跨维度共用一个编号空间，故格号本身已经唯一
     * （见 {@link #开辟} 的说明）。空间自己记着它在哪个维度。</p>
     */
    private static final Map<Long, 结界空间> 主表 = new ConcurrentHashMap<>();

    /**
     * 「拥有者 + 款式」→ 格号（<b>派生指针</b>，不是第二份真相）。
     *
     * <p>只存格号而不存空间对象：存对象就等于同一块地方有两个引用，
     * 而"改了主表忘了改这里"会让驻留款指向一块过期的描述。存格号则最坏
     * 只是查不到（主表被清过），而那种情况下退化成"分一块新地方"是安全的。</p>
     *
     * <p>只有驻留款在此留痕。战斗款每次都开辟新空间，没有"我的那一格"这回事。</p>
     */
    private static final Map<驻留键, Long> 驻留索引 = new ConcurrentHashMap<>();

    /**
     * 驻留索引的键。
     *
     * <p>做成 record 而不是拼字符串：拼串要选分隔符，而 UUID 与
     * ResourceLocation 都可能含冒号，选错分隔符会让两个不同的键碰撞成一个，
     * 症状是两个人共用同一块地方。record 的 equals 逐字段比较，没有这个问题。</p>
     *
     * <p>键必须<b>带上款式</b>：同一个人可以同时拥有多种驻留结界（一处居所、
     * 一处仪式场），它们各自是一块地方。只用玩家当键会让第二种覆盖第一种，
     * 表现为「进我的家却进到了神殿」。</p>
     */
    public record 驻留键(UUID 拥有者, ResourceLocation 模板ID) {

        /**
         * 无主结界（命令生成）的占位拥有者。
         *
         * <p>用一个固定 UUID 而不是允许 {@code null} 键：{@code Map} 能存 null 键，
         * 但 NBT 写不出 null UUID，于是读回来时这条会丢——表现为
         * 「命令开的口袋空间重启后换了一格」。给它一个真实的零 UUID，
         * 读写两端就完全对称。</p>
         *
         * <p>另外 {@code ConcurrentHashMap} 根本不接受 null 键，会直接抛异常。</p>
         */
        public static final UUID 无主 = new UUID(0L, 0L);

        public static 驻留键 of(@Nullable UUID 拥有者, ResourceLocation 模板ID) {
            return new 驻留键(拥有者 != null ? 拥有者 : 无主, 模板ID);
        }
    }

    // ==================== 开辟与查询 ====================

    /**
     * 开辟一块新地方并登记。
     *
     * <p>格号由调用方（{@code 结界世界数据}）从单调计数器取，本方法不自行分配——
     * 计数器必须持久化，而本表是静态的。两者的分工是：谁持久化谁发号，
     * 谁被生成器查谁存表。</p>
     *
     * @return 新建的空间；格号已被占用时返回<b>已有的那块</b>并记一条警告
     *         （格号不回收，故重复只可能是数据异常；此时保留旧的，
     *         因为那一格的地形已按旧描述生成过了）
     */
    static 结界空间 开辟(long 格号,
                        结界模板 模板,
                        @Nullable Direction 朝向,
                        double 请求半边长,
                        @Nullable Boolean 请求竖直循环) {
        结界空间 新的 = 结界空间.开辟(格号, 模板, 朝向, 请求半边长, 请求竖直循环);
        结界空间 旧的 = 主表.putIfAbsent(格号, 新的);
        if (旧的 != null) {
            PuellaMagi.LOGGER.warn("[结界] 格 {} 已是 {}，忽略新的 {}",
                    格号, 旧的.获取模板ID(), 模板.ID());
            return 旧的;
        }
        return 新的;
    }

    /**
     * 查一块地方。
     *
     * <p>返回 {@code null} 表示这一格从未被开辟过。区块生成器据此把那片空间
     * 当作<b>虚空</b>——而不是默认内容。理由：默认内容会让格与格之间的空地
     * 也长出地面，玩家虽然走不到（鬼打墙拦着），但那些区块一旦被生成就白占存档，
     * 而虚空区块几乎不占空间。</p>
     */
    @Nullable
    public static 结界空间 查(long 格号) {
        return 主表.get(格号);
    }

    /**
     * 查此人这一款驻留结界的地方。
     *
     * @return 那块地方；从未进过、或它已被 {@code reset} 弃用时返回 {@code null}
     */
    @Nullable
    static 结界空间 查驻留(@Nullable UUID 拥有者, ResourceLocation 模板ID) {
        Long 格号 = 驻留索引.get(驻留键.of(拥有者, 模板ID));
        return 格号 != null ? 主表.get(格号) : null;
    }

    /**
     * 把一块地方登记为某人这一款的驻留地。
     *
     * <p>与 {@link #开辟} 分开而不是合并成一个"开辟并驻留"：战斗款也要开辟，
     * 但绝不该留下驻留指针。合并就意味着要在里面判款式，而那是
     * {@code 结界重置策略} 的职责，不该在存储层再判一次。</p>
     */
    static void 登记驻留(@Nullable UUID 拥有者, ResourceLocation 模板ID, long 格号) {
        驻留索引.put(驻留键.of(拥有者, 模板ID), 格号);
    }

    /**
     * 弃用此人这一款的驻留地——{@code reset} 的实质。
     *
     * <h3>为什么只摘指针，不删空间</h3>
     * 那一格的区块<b>已经生成并存档</b>。删掉空间描述后，若那片区块因任何原因
     * 需要补生成（视距变大、区块文件损坏后重建），生成器查不到描述就会按虚空生成，
     * 于是那一格里出现"一半有地形、一半是虚空"的接缝。
     *
     * <p>摘掉指针之后，下次进入会 {@link #开辟} 一块<b>新</b>地方，
     * 旧地方从此无人可达但描述完好——那正是"弃用"的准确含义。
     * 它留下的存档垃圾由区块清理去处理，那是另一件事。</p>
     *
     * @return 被弃用的格号；本来就没有记录时返回 {@code -1}
     */
    static long 弃用驻留(@Nullable UUID 拥有者, ResourceLocation 模板ID) {
        Long 格号 = 驻留索引.remove(驻留键.of(拥有者, 模板ID));
        return 格号 != null ? 格号 : -1L;
    }

    /**
     * 这一格是不是某人的驻留地。
     *
     * <p>{@linkplain 结界空间回收器 回收}的第一道判据：有主就绝不能删。
     * 反向扫驻留索引的值而不是给它建一张反向表——驻留地数量是玩家数级别的，
     * 而这个问题只在关服时问一次；多一张反向表就多一处要保持同步的状态。</p>
     */
    static boolean 是否被驻留(long 格号) {
        return 驻留索引.containsValue(格号);
    }

    /**
     * 把一块地方从册子里彻底移除——只有{@linkplain 结界空间回收器 回收}该调。
     *
     * <h3>为什么这是本类唯一违反「只增不删」的方法</h3>
     * 类注释那条不变式的理由是「已生成的地形是永久事实，描述它的记录必须同样永久」。
     * 而回收器<b>连地形一起删掉</b>，于是那个前提不再成立：地形没了，
     * 留着描述反而有害——那格边缘若被补生成，会长出与「已无地形」矛盾的内容。
     *
     * <p>换句话说这不是例外，而是同一条规则的另一半：<b>记录与地形同生共死</b>。
     * 也正因如此，它必须与文件删除在同一个流程里，不能单独暴露给别处调用。</p>
     */
    static void 移除(long 格号) {
        主表.remove(格号);
    }

    public static int 获取空间数() {
        return 主表.size();
    }

    public static int 获取驻留数() {
        return 驻留索引.size();
    }

    /** 全部空间的只读视图，供调试命令与格号计数器校正使用。 */
    public static Collection<结界空间> 获取全部空间() {
        return Collections.unmodifiableCollection(主表.values());
    }

    /** 驻留索引的只读视图，供调试命令输出。 */
    public static Map<驻留键, Long> 获取驻留索引视图() {
        return Collections.unmodifiableMap(驻留索引);
    }

    /** 关服时清空。不清会让上一局的空间描述污染下一个存档（见类注释）。 */
    public static void 清空() {
        主表.clear();
        驻留索引.clear();
    }

    // ==================== 持久化 ====================

    /**
     * 序列化全部空间。由 {@code 结界世界数据#写入NBT} 调用。
     */
    public static ListTag 写入空间表() {
        ListTag 列表 = new ListTag();
        for (结界空间 空间 : 主表.values()) {
            列表.add(空间.写入NBT());
        }
        return 列表;
    }

    /**
     * 序列化驻留指针。
     *
     * <p>与空间表分开写，但在<b>同一份 NBT</b> 里（见 {@code 结界世界数据} 的写入）：
     * 两者必须同时成功，否则会出现「地方还在但不知道属于谁」或反之。</p>
     */
    public static ListTag 写入驻留索引() {
        ListTag 列表 = new ListTag();
        for (Map.Entry<驻留键, Long> 项 : 驻留索引.entrySet()) {
            CompoundTag 条 = new CompoundTag();
            条.putUUID(结界常量.NBT_拥有者, 项.getKey().拥有者());
            条.putString(结界常量.NBT_模板, 项.getKey().模板ID().toString());
            条.putLong(结界常量.NBT_格号, 项.getValue());
            列表.add(条);
        }
        return 列表;
    }

    /**
     * 反序列化。
     *
     * <p>先清空再读：读档可能发生在同一进程的第二个存档上。</p>
     *
     * <p>单条读坏就跳过，不中断整份加载——宁可丢一块地方的描述
     * （那一格退化为虚空），也不要让所有地方一起丢。</p>
     */
    public static void 从NBT加载(ListTag 空间列表, ListTag 驻留列表) {
        主表.clear();
        驻留索引.clear();

        for (int i = 0; i < 空间列表.size(); i++) {
            结界空间 空间 = 结界空间.从NBT读取(空间列表.getCompound(i));
            if (空间 == null) {
                continue;
            }
            // 款式可能已被删除（模组更新）。不在这里回落，因为回落会把
            // 一个「款式没了」的问题写死进存档；查表时的兜底已经处理了它，
            // 且那条路径会留下明确日志。
            if (!结界模板注册表.含有(空间.获取模板ID())) {
                PuellaMagi.LOGGER.warn("[结界] 格 {} 引用的款式 {} 已不存在，将按兜底款式生成",
                        空间.获取格号(), 空间.获取模板ID());
            }
            主表.put(空间.获取格号(), 空间);
        }

        for (int i = 0; i < 驻留列表.size(); i++) {
            CompoundTag 条 = 驻留列表.getCompound(i);
            if (!条.hasUUID(结界常量.NBT_拥有者) || !条.contains(结界常量.NBT_模板)) {
                continue;
            }
            ResourceLocation 模板ID = ResourceLocation.tryParse(
                    条.getString(结界常量.NBT_模板));
            if (模板ID == null) {
                continue;
            }
            long 格号 = 条.getLong(结界常量.NBT_格号);
            // 指向不存在的空间就丢弃这条指针：留着会让驻留款查到 null 之后
            // 反复开辟新地方，而每次都以为自己是第一次进。
            if (!主表.containsKey(格号)) {
                PuellaMagi.LOGGER.warn("[结界] 驻留指针指向不存在的格 {}，已丢弃", 格号);
                continue;
            }
            驻留索引.put(new 驻留键(条.getUUID(结界常量.NBT_拥有者), 模板ID), 格号);
        }

        PuellaMagi.LOGGER.info("[结界] 空间册载入 {} 块地方，其中 {} 块有主",
                主表.size(), 驻留索引.size());
    }
}
