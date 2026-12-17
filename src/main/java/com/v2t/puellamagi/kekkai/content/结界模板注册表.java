// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/content/结界模板注册表.java

package com.v2t.puellamagi.kekkai.content;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.kekkai.api.结界模板;
import com.v2t.puellamagi.kekkai.api.结界重置策略;
import com.v2t.puellamagi.kekkai.api.entry.环绕盒形态;
import com.v2t.puellamagi.kekkai.api.entry.正面门形态;
import com.v2t.puellamagi.kekkai.config.结界配置;
import com.v2t.puellamagi.kekkai.结界常量;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import com.v2t.puellamagi.foundation.data.资源工具;

import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ID → {@link 结界模板} 的查表。
 *
 * <h2>为什么模板与内容是两张表</h2>
 * 它们的读者不同：内容表在<b>区块生成线程</b>上被高频查询，
 * 模板表在<b>主线程</b>上被展开与规则判定查询。更要紧的是两者的数量级不同——
 * 一份「剑山」内容可以被「可破坏的剑山」与「不可破坏的剑山」两个模板共用，
 * 合成一张表就意味着复制整份内容才能改一个布尔值（见 {@code 结界模板} 的分界说明）。
 *
 * <h2>缺失时回落到默认模板，而不是抛异常</h2>
 * 模板 ID 来自存档与技能层，都属于可能过期的输入（模组更新删掉了某个模板）。
 * 抛异常会让读档整体失败，把一个「某个结界款式没了」的小问题升级成弃档。
 * 回落到默认模板则最坏情况是那个结界变成一片平地——里面的人仍站得住，
 * 且日志明确指出是哪个 ID 缺失。
 */
public final class 结界模板注册表 {

    private 结界模板注册表() {
        throw new UnsupportedOperationException("注册表类不可实例化");
    }

    /**
     * 默认模板 ID。
     *
     * <p>它承担两个职责：命令与技能未指定款式时的取值，以及任何查表失败的兜底。
     * 合成一个而不是分开两个，是因为「找不到你要的那个」与「你没指定」
     * 在表现上应当一致——都给出这个存档里最基本、最不会出错的那种结界。</p>
     */
    public static final ResourceLocation 默认模板ID = 资源工具.本mod("default");

    private static final Map<ResourceLocation, 结界模板> 表 = new ConcurrentHashMap<>();

    /** 已经为哪些缺失 ID 报过警。理由同 {@code 结界内容注册表}：避免逐次调用刷屏。 */
    private static final Map<ResourceLocation, Boolean> 已警告 = new ConcurrentHashMap<>();

    /**
     * 已被某个模板声明为「结界空间」的那些维度。
     *
     * <p>由注册<b>派生</b>而不是另外维护一张清单：一个维度之所以是结界维度，
     * 恰恰因为有模板开在它里面，两者是同一件事。若另写一份清单，就会出现
     * 「注册了模板但忘了登记维度」——那时 {@link #是结界维度} 对它返回 false，
     * 于是结界内部的方块保护、滞留者救援全部失效，而结界本身看起来完全正常。</p>
     */
    private static final java.util.Set<ResourceKey<Level>> 结界维度集 =
            ConcurrentHashMap.newKeySet();

    public static void 注册(结界模板 模板) {
        结界模板 旧 = 表.put(模板.ID(), 模板);
        if (旧 != null) {
            PuellaMagi.LOGGER.warn("[结界] 模板 {} 被重复注册，后者生效", 模板.ID());
        }
        // 覆盖注册时不从集合里摘掉旧维度：那个维度可能仍被别的模板使用，
        // 而「还有谁在用」需要反向索引才能知道。多留一个条目的代价只是
        // 一次多余的 查询所属（结论仍然正确）；少一个则会让保护静默失效。
        结界维度集.add(模板.求结界维度());
        if (!结界内容注册表.含有(模板.内容ID())) {
            // 只警告不拒绝：注册顺序可能是模板先于内容。真正的缺失会在
            // 生成区块时由内容注册表再次兜底，那时才是不可逆的时点。
            PuellaMagi.LOGGER.warn("[结界] 模板 {} 引用了尚未注册的内容 {}",
                    模板.ID(), 模板.内容ID());
        }
        if (!入口形态注册表.含有(模板.入口形态ID())) {
            // 同上，只警告。回落发生在取形态那一刻（见 入口形态注册表#获取或默认），
            // 后果是"进入方式变成了环绕盒"，可见且不致命。
            PuellaMagi.LOGGER.warn("[结界] 模板 {} 引用了尚未注册的入口形态 {}",
                    模板.ID(), 模板.入口形态ID());
        }
    }

    /**
     * 取模板；查不到时回落到默认模板（理由见类注释）。
     *
     * <p>永不返回 {@code null}。</p>
     */
    public static 结界模板 获取或默认(ResourceLocation id) {
        if (id != null) {
            结界模板 模板 = 表.get(id);
            if (模板 != null) {
                return 模板;
            }
            if (已警告.putIfAbsent(id, Boolean.TRUE) == null) {
                PuellaMagi.LOGGER.error("[结界] 模板 {} 未注册，回落为默认模板", id);
            }
        }
        结界模板 默认 = 表.get(默认模板ID);
        if (默认 != null) {
            return 默认;
        }
        // 连默认模板都没注册：只可能是 注册内置 从未被调用。就地造一个，
        // 让结界系统仍然可用——否则展开会一路失败，而根因（漏了一次初始化调用）
        // 完全不会出现在症状里。
        PuellaMagi.LOGGER.error("[结界] 默认模板缺失，请检查 结界模板注册表#注册内置 是否被调用");
        return 应急模板();
    }

    public static boolean 含有(ResourceLocation id) {
        return id != null && 表.containsKey(id);
    }

    /** 全部已注册 ID（供命令补全与调试输出）。 */
    public static Collection<ResourceLocation> 获取全部ID() {
        return Collections.unmodifiableCollection(表.keySet());
    }

    /**
     * 全部款式，按<b>类别</b>分组排序：先战斗用（每次重置），再生存用（驻留）。
     *
     * <h3>为什么类别只在这里体现，而不做成命令参数</h3>
     * 类别不是独立信息——它由款式的 {@code 结界重置策略} 唯一决定。若让命令
     * 多收一个「战斗 / 生存」参数，就等于允许人打出 {@code 战斗 口袋空间}
     * 这种与款式本身矛盾的组合，而那时只有两条路：静默忽略（参数纯装饰），
     * 或报错（多打一个词只为了被拒绝）。两条都不好。
     *
     * <p>真正想要的是「看得见的分组」，那属于展示层。故排序放在这里，
     * 命令的补全与 {@code templates} 输出共用它，而类别的唯一来源仍是模板。
     * 新增款式自动归入正确的一组，不需要在任何地方登记。</p>
     *
     * <p>组内按 ID 字典序，让同一份存档的输出顺序稳定可复现——
     * {@code ConcurrentHashMap} 的迭代顺序不保证，而调试时要对照两次输出。</p>
     */
    public static List<结界模板> 按类别排序() {
        return 表.values().stream()
                .sorted(Comparator
                        // 战斗用（非驻留）排前：它是最常用来验证的那一类
                        .comparing((结界模板 模板) -> 模板.是否驻留())
                        .thenComparing(模板 -> 模板.ID().toString()))
                .toList();
    }

    /**
     * 战斗用款式 ID：每次展开都是干净的一格，地形不可破坏。
     *
     * <p>暴露成常量而不是让调用方打字面量：技能层要按 ID 展开，
     * 而 ID 打错的后果是静默回落到默认模板（那是一片空地）。</p>
     */
    public static final ResourceLocation 战斗模板ID = 资源工具.本mod("battle");

    /** 生存用（口袋空间）款式 ID：同一个人永远回到同一格，可自由改造。 */
    public static final ResourceLocation 口袋模板ID = 资源工具.本mod("pocket");

    /**
     * 注册内置模板。
     *
     * <p>内容 ID <b>从内容实例上读</b>而不是写字面量：那样这里与内容类之间
     * 只有一处定义，改内容 ID 不会留下一个指向旧名的模板。</p>
     */
    public static void 注册内置() {
        // 内容与形态必须先在表里，否则 注册 里那两句一致性检查会误报
        结界内容注册表.注册内置();
        入口形态注册表.注册内置();

        // ---- 默认：最朴素的一片空地，同时是任何查表失败的兜底 ----
        // 入口用环绕盒：它是最保守的那一种（见 入口形态注册表#默认形态）。
        注册(new 结界模板(
                默认模板ID,
                黑石平原内容.实例.获取ID(),
                结界常量.结界维度ID,
                环绕盒形态.实例.获取ID(),
                结界配置.获取默认半边长(),
                结界配置.是否默认竖直循环(),
                false,
                结界重置策略.每次重置));

        // ---- 战斗用：领域展开 ----
        // 每次重置 + 不可破坏：地形是演出的一部分，且下一场战斗必须是干净的舞台。
        // 「上一场把地形炸了怎么修」在这个策略下不成为问题——换一格即可（见 结界重置策略）。
        //
        // 入口用<b>正面门</b>，与生存用同一道：门立在施法者面前，主动走进去才入场，
        // 不会把附近的人一起卷进去。两种结界共用同一种入口形态是刻意的——
        // 「怎么进去」与「进去之后干什么」是两件独立的事，不该被款式绑死。
        注册(new 结界模板(
                战斗模板ID,
                试炼场内容.实例.获取ID(),
                结界常量.结界维度ID,
                正面门形态.实例.获取ID(),
                结界配置.获取默认半边长(),
                false,
                false,
                结界重置策略.每次重置));

        // ---- 生存用：口袋空间 ----
        // 保留状态 + 可破坏：这是玩家经营出来的地方，改造本身就是玩法，
        // 且下次进去必须还是上次离开的样子。
        //
        // 入口用<b>正面门</b>：口袋空间是"我要去我家"，那是一次主动的、
        // 可以反复走进走出的通行，而不是一场把周围环境替换掉的演出。
        // 一道立在面前的门恰好表达这件事，且不会把附近的人一起卷进去。
        //
        // 内容与战斗款<b>同一份</b>是刻意的：三个维度（内容 / 入口 / 运作规则）
        // 各自独立，这里用同内容 + 同入口 + 不同规则来证明「怎么进去」与
        // 「进去之后干什么」真的正交（见 结界模板 的分界说明）。
        注册(new 结界模板(
                口袋模板ID,
                试炼场内容.实例.获取ID(),
                结界常量.结界维度ID,
                正面门形态.实例.获取ID(),
                结界配置.获取默认半边长(),
                false,
                true,
                结界重置策略.保留状态));

        PuellaMagi.LOGGER.info("[结界] 已注册 {} 个模板", 表.size());
    }

    /**
     * 这个维度是不是某一款结界的空间。
     *
     * <h3>它替代了什么</h3>
     * 各处曾直接写 {@code 玩家.level().dimension().equals(结界常量.结界维度)}。
     * 那是在问「你在<b>那一个</b>结界维度里吗」，而真正想问的是
     * 「你在<b>任何</b>结界维度里吗」——两者在只有一个结界维度时恰好等价，
     * 于是等价被当成了定义。第二个结界维度一出现，那些判断就会对它一律返回
     * false：里面的方块保护失效、滞留者救不出来，而结界看起来毫无异常。
     *
     * <h3>为什么这仍然只是快速排除</h3>
     * 「他属于哪个结界」的权威答案在 {@code 结界管理器#查询所属}（按成员名单查），
     * 因为同一个维度里并存着多个结界，各自模板不同。本方法只用来在绝大多数
     * 情形（人在普通世界）下省掉那次查询，不承担任何判定。
     */
    public static boolean 是结界维度(ResourceKey<Level> 维度) {
        return 结界维度集.contains(维度);
    }

    /**
     * 默认模板都缺失时的最后兜底。
     *
     * <p>不缓存进表：进表会让「初始化漏调用」这个真正的问题被永久掩盖，
     * 之后每次查表都成功，日志里那一行错误也就没人再看。</p>
     */
    private static 结界模板 应急模板() {
        return new 结界模板(默认模板ID, 黑石平原内容.实例.获取ID(),
                结界常量.结界维度ID,
                环绕盒形态.实例.获取ID(),
                结界配置.获取默认半边长(), false, false,
                结界重置策略.每次重置);
    }
}
