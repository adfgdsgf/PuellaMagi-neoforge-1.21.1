// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/system/结界世界数据.java

package com.v2t.puellamagi.kekkai.system;

import com.v2t.puellamagi.core.data.模组世界数据;
import com.v2t.puellamagi.kekkai.api.结界模板;
import com.v2t.puellamagi.kekkai.结界常量;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import com.v2t.puellamagi.kekkai.api.结界阶段;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 全部<b>展开事件</b>的持久化存储 + 三套索引。
 *
 * <h2>本类只管「事件」，「地方」归 {@code 结界空间册}</h2>
 * 这条分界是重构的结果，也是本类瘦身的原因。曾经这里同时管着两件事：
 * 结界实例（事件）与驻留册（地方的归属）。而那两者的生命周期<b>差一个量级</b>——
 * 注释里当时就写着「它的生命周期比结界实例长得多」，那句话本身就是分界的证据。
 *
 * <p>现在「地方」全部住在 {@code 结界空间册}（含它的驻留指针），
 * 本类只存"此刻有哪些结界正被展开着"。{@link #下一格号} 留在这里，
 * 因为它必须持久化而空间册是静态表（见该字段注释）。</p>
 *
 * <h2>为什么事件也要持久化——它看起来是"临时"的</h2>
 * 结界通常只存续几十秒，直觉上不值得存档。但存档不是为了正常流程，而是为了
 * <b>存档保存发生在结界存续期间</b>这一必然事件：玩家在结界里退出游戏、
 * 服务器在战斗中重启，此时若结界只存在内存里，重启后会得到一个
 * <b>身处结界维度、却不属于任何结界的玩家</b>——他站在一片空白里，
 * 没有边界约束，也没有任何逻辑会把他送回去，只能靠管理员手动传送。
 *
 * <h2>三套索引，一份真相</h2>
 * 主表是 {@code ID → 实例}。另外两张都是<b>派生索引</b>，读档时由主表重建
 * （见 {@link #纳入}）——存一份就可能与主表不一致：
 *
 * <ul>
 *   <li>{@link #成员索引}：「这个实体在谁的结界里」是每 tick 每实体都要问的问题。
 *       遍历所有结界的成员表是 O(结界数 × 成员数)。</li>
 *   <li>{@link #占用索引}：「这块地方此刻有没有被展开着」。它挡住的是
 *       <b>同一块地方被展开两次</b>——旧结构下这件事无人可挡（见其注释）。</li>
 * </ul>
 */
public final class 结界世界数据 extends 模组世界数据 {

    /** 结界ID → 实例（主表，唯一真相）。 */
    private final Map<UUID, 结界实例> 结界表 = new HashMap<>();
    // 同一批实例供阶段更新与所有移动玩家共用，成员、阶段变化仍从实例读取。
    private Collection<结界实例> 实例快照;

    /**
     * 成员UUID → 所属结界ID（反向索引，派生数据）。
     *
     * <p>一个成员只能属于一个结界：值是单个 ID 而非集合。
     * 这不是简化，而是设计约束——两个结界同时管一个人时，
     * 边界折返会把他在两套几何之间来回拉扯。加入前由
     * {@link #查询所属结界} 检查即可挡住。</p>
     */
    private final Map<UUID, UUID> 成员索引 = new HashMap<>();

    /**
     * 格号 → 正在显现它的结界ID（派生索引）。
     *
     * <h3>它挡住的是一个旧结构下无人可挡的缺陷</h3>
     * 驻留款对同一个 (拥有者, 款式) 恒返回同一个格号，而展开流程<b>不检查</b>
     * 那块地方是否已经有实例在管。于是连着执行两次展开，会得到两个不同 UUID、
     * 却占据同一块地方的实例：各自摆一套循环面、各自推进阶段、各自收束。
     *
     * <p>成员索引挡不住这件事——它只保证"一个人不同时属于两个结界"，
     * 而这里的问题是"一块地方同时被两个结界声称"。两者是<b>不同</b>的约束，
     * 需要各自的索引。</p>
     *
     * <p>战斗款理论上不会撞（每次拿新格号），但索引对两类一视同仁：
     * 让约束依赖"某一类不会犯"是脆弱的，而多一张索引的成本只是一次 put。</p>
     */
    private final Map<Long, UUID> 占用索引 = new HashMap<>();

    /**
     * 下一个可用格号（单调递增，绝不回收）。
     *
     * <p>为什么在本类而不在 {@code 结界空间册}：格号必须<b>持久化</b>且跨重启不重复
     * （理由见 {@code 结界区域分配器} 类注释），而空间册是静态表（它要被区块生成
     * 工作线程直接查，拿不到 server 引用）。静态字段不随存档走，单人游戏里
     * 换一个存档就会接着上一局的号往下发。故计数器必须落在 SavedData 上。</p>
     */
    private long 下一格号 = 0L;

    // ==================== 获取 ====================

    public 结界世界数据() {
        super();
    }

    /**
     * 取本存档的结界数据。
     *
     * <p>挂在 overworld 的 DataStorage 上（{@code 模组世界数据} 的既有约定），
     * 而<b>不是</b>挂在结界维度上。理由：结界维度可能因为没人访问而未加载，
     * 而"有哪些结界"这个问题在任何维度都可能被问到。数据的存放位置不该
     * 依赖于它所描述的那个维度是否活着。</p>
     */
    public static 结界世界数据 获取(MinecraftServer server) {
        return 获取数据(server,
                结界常量.世界数据名,
                结界世界数据::new,
                tag -> {
                    结界世界数据 data = new 结界世界数据();
                    data.从NBT加载(tag);
                    return data;
                });
    }

    // ==================== 格号分配 ====================

    /**
     * 取一个新格号并推进计数器。
     *
     * <p>调用即消耗，故只该在<b>确实要创建结界</b>时调用。
     * 若在校验之前就取号，失败的展开会白白吃掉格号——虽然格号用不完，
     * 但会让"结界数"与"格号"对不上，调试时难以判断某格属于谁。</p>
     */
    public long 分配格号() {
        long 号 = 下一格号;
        下一格号 = 号 + 1L;
        标记已修改();
        return 号;
    }

    public long 查看下一格号() {
        return 下一格号;
    }

    // ==================== 求地方（展开的第一步） ====================

    /**
     * 求这次展开该用<b>哪一块地方</b>——战斗款与生存款在此分道，且<b>只在此分道</b>。
     *
     * <h3>两条路的全部差别</h3>
     * <ul>
     *   <li>{@linkplain com.v2t.puellamagi.kekkai.api.结界重置策略#每次重置 战斗款}：
     *       开辟一块从未用过的地方。那片空间此前不存在任何区块，第一次被访问时
     *       由生成器按内容原样长出来，故<b>天然干净</b>——「上一场把地形炸了」
     *       不需要任何修复，因为那块地方已经被弃用。</li>
     *   <li>{@linkplain com.v2t.puellamagi.kekkai.api.结界重置策略#保留状态 生存款}：
     *       按「拥有者 + 款式」查回<b>同一块</b>地方。那一格的区块早已生成并存档，
     *       玩家搭的东西都在里面——与主世界的一片区块没有区别。所以这里不需要、
     *       也不该有任何「保存玩家改动」的逻辑，那是原版自己做的事。</li>
     * </ul>
     *
     * <h3>为什么几何参数传进来，而不是展开时再定</h3>
     * 半边长与竖直循环属于<b>地方</b>（见 {@code 结界空间} 类注释）。对生存款，
     * 若这次展开传了个不同的半边长，返回的仍是原来那块地方、原来的尺寸——
     * 请求被<b>忽略</b>，这正是想要的：循环周期不能因为一次展开而改变，
     * 否则上次在 35 格处搭的东西会落到 24 格的循环范围之外，永远走不到。
     *
     * <p>反过来对战斗款，这两个参数在开辟新地方时生效。同一个方法、
     * 两种取值，差别全部来自重置策略。</p>
     *
     * @param 请求半边长 传非正数表示"用款式默认值"；对已存在的驻留地无效
     * @param 请求竖直循环 {@code null} 表示"用款式默认值"；对已存在的驻留地无效
     */
    public 结界空间 求地方(结界模板 模板,
                          @Nullable UUID 拥有者,
                          @Nullable Direction 朝向,
                          double 请求半边长,
                          @Nullable Boolean 请求竖直循环) {
        if (模板.是否驻留()) {
            结界空间 已有 = 结界空间册.查驻留(拥有者, 模板.ID());
            if (已有 != null) {
                return 已有;
            }
        }

        // 战斗款每次都到这里；生存款只在第一次到这里。
        // 两者共用同一个单调计数器，故编号空间只有一个，绝不会撞号——
        // 若给驻留格另开一套编号，两套号映射到同一片坐标，一场战斗就会开在某人家里。
        long 格号 = 分配格号();
        结界空间 空间 = 结界空间册.开辟(格号, 模板, 朝向, 请求半边长, 请求竖直循环);

        // 驻留指针在这里留下，于是"下次还是这一块"从此成立。
        // 战斗款不留指针——它没有"我的那一格"这回事。
        if (模板.是否驻留()) {
            结界空间册.登记驻留(拥有者, 模板.ID(), 格号);
        }
        标记已修改();
        return 空间;
    }

    /**
     * 弃用此人这一款的驻留地——{@code reset} 的实质。
     *
     * <p>只摘驻留指针，空间描述留在册子里（理由见 {@code 结界空间册#弃用驻留}）。
     * 下次进入会开辟一块新地方，旧地方从此无人可达。</p>
     *
     * <p>代价是玩家在那一格里搭的东西不再可达。这正是 reset 的语义，
     * 故它必须是<b>显式命令</b>，绝不能被任何自动流程调用。</p>
     *
     * @return 被弃用的格号；本来就没有记录时返回 {@code -1}
     */
    public long 弃用驻留地(@Nullable UUID 拥有者, ResourceLocation 模板ID) {
        long 格号 = 结界空间册.弃用驻留(拥有者, 模板ID);
        if (格号 >= 0L) {
            标记已修改();
        }
        return 格号;
    }

    // ==================== 占用查询 ====================

    /**
     * 这块地方此刻有没有被某次展开占着。
     *
     * <p>它回答的是「一块地方能不能再被展开一次」，与
     * {@link #查询所属结界} 的「一个人在谁的结界里」是<b>两个不同的约束</b>，
     * 故各有一张索引（见 {@link #占用索引} 注释）。</p>
     *
     * @return 正在显现这块地方的结界；无人占用时返回 {@code null}
     */
    @Nullable
    public 结界实例 查询占用(long 格号) {
        UUID 结界ID = 占用索引.get(格号);
        return 结界ID != null ? 结界表.get(结界ID) : null;
    }

    // ==================== 结界增删查 ====================

    /** 拒绝重复实例、重复空间或重复成员时，三张表均不改变。 */
    public boolean 登记(结界实例 实例) {
        if (!纳入(实例)) return false;
        标记已修改();
        return true;
    }

    private boolean 纳入(结界实例 实例) {
        UUID id = 实例.获取ID();
        long cell = 实例.获取格号();
        if (结界表.containsKey(id) || 占用索引.containsKey(cell)) return false;
        var members = 实例.获取成员集合();
        if (members.stream().anyMatch(成员索引::containsKey)) return false;
        结界表.put(id, 实例);
        实例快照 = null;
        占用索引.put(cell, id);
        for (UUID member : members) 成员索引.put(member, id);
        return true;
    }

    /**
     * 注销结界并清掉它名下的全部成员索引。
     *
     * <p>索引必须在这里一起清：若只删主表，成员索引会留下指向已消失结界的
     * 悬垂条目，之后 {@link #查询所属结界} 会返回一个查不到实例的 ID。
     * 那种"有 ID 没实例"的状态会让调用方要么判空要么崩，是典型的索引泄漏。</p>
     */
    @Nullable
    public 结界实例 注销(UUID 结界ID) {
        结界实例 实例 = 结界表.remove(结界ID);
        if (实例 != null) {
            实例快照 = null;
            占用索引.remove(实例.获取格号(), 结界ID);
            for (UUID 成员 : 实例.获取成员集合()) 成员索引.remove(成员, 结界ID);
            标记已修改();
        }
        return 实例;
    }

    @Nullable
    public 结界实例 获取结界(UUID 结界ID) {
        return 结界表.get(结界ID);
    }

    /** 结构不可变的浅快照，登记和注销后重新生成，允许遍历期间收束。 */
    public Collection<结界实例> 获取全部结界() {
        if (实例快照 == null) 实例快照 = java.util.List.copyOf(结界表.values());
        return 实例快照;
    }

    public int 获取结界数() {
        return 结界表.size();
    }

    // ==================== 成员索引 ====================

    /**
     * 此人当前属于哪个结界。
     *
     * @return 结界实例；不在任何结界里时返回 {@code null}
     */
    @Nullable
    public 结界实例 查询所属结界(UUID 成员) {
        UUID 结界ID = 成员索引.get(成员);
        return 结界ID != null ? 结界表.get(结界ID) : null;
    }

    /**
     * 把成员登记进某结界（同时更新主表与索引）。
     *
     * <p>两处更新收在一个方法里，是为了让"实例的成员表"与"反向索引"
     * 无法分别被修改——分开暴露的话，任何一处漏调就产生不一致。</p>
     *
     * @return {@code false} 表示此人已在<b>某个</b>结界里（可能是别的结界），
     *         调用方应拒绝本次卷入
     */
    public boolean 加入成员(UUID 结界ID, UUID 成员, 结界实例.归还位置 归还) {
        if (成员索引.containsKey(成员)) {
            return false;
        }
        结界实例 实例 = 结界表.get(结界ID);
        if (实例 == null) {
            return false;
        }
        if (!实例.加入成员(成员, 归还)) {
            return false;
        }
        成员索引.put(成员, 结界ID);
        标记已修改();
        return true;
    }

    /**
     * 把成员从它所在的结界移出，返回归还位置。
     *
     * <p>不需要传结界 ID——反向索引已经知道他在哪。少一个参数就少一处
     * "传错了结界 ID"的可能。</p>
     *
     * @return 他被卷入前的位置；不在任何结界时返回 {@code null}
     */
    @Nullable
    public 结界实例.归还位置 移除成员(UUID 成员) {
        UUID 结界ID = 成员索引.remove(成员);
        if (结界ID == null) {
            return null;
        }
        结界实例 实例 = 结界表.get(结界ID);
        if (实例 == null) {
            return null;
        }
        标记已修改();
        return 实例.移除成员(成员);
    }

    /** 反向索引的只读视图，供调试命令输出。 */
    public Map<UUID, UUID> 获取成员索引视图() {
        return Collections.unmodifiableMap(成员索引);
    }

    // ==================== 持久化 ====================

    /**
     * 读档。
     *
     * <h3>顺序是硬要求：空间册必须先于结界表</h3>
     * 空间册描述「每一块地方长什么样」，是区块生成的输入，也是结界实例
     * 还原自己那块地方的前提（见 {@code 结界实例#从NBT读取} 的空间查表）。
     *
     * <p>若晚于结界表读，两件事会同时坏：其一，这期间任何一次区块生成都会
     * 把已开辟的地方当作无主空间生成成虚空，而那片虚空会被存下来、此后永远不一致；
     * 其二，结界实例查不到自己的空间，整条被丢弃。</p>
     */
    @Override
    protected void 从NBT加载(CompoundTag tag) {
        结界表.clear();
        实例快照 = null;
        成员索引.clear();
        占用索引.clear();

        下一格号 = tag.getLong(结界常量.NBT_下一格);

        // 地方先读（顺序理由见方法注释）。空间与驻留指针一起交给空间册，
        // 由它保证「指针不会指向不存在的地方」。
        结界空间册.从NBT加载(
                tag.getList(结界常量.NBT_空间表, Tag.TAG_COMPOUND),
                tag.getList(结界常量.NBT_驻留册, Tag.TAG_COMPOUND));

        ListTag 列表 = tag.getList(结界常量.NBT_结界表, Tag.TAG_COMPOUND);
        var saved = new ArrayList<结界实例>();
        for (int i = 0; i < 列表.size(); i++) {
            var instance = 结界实例.从NBT读取(列表.getCompound(i));
            if (instance != null) saved.add(instance);
        }
        // 旧档可能重复展开同一格。优先保留仍可用的首次展开，不依赖哈希表顺序。
        saved.sort(Comparator.comparing((结界实例 item) -> !item.是否生效())
                .thenComparing(item -> item.获取阶段() == 结界阶段.收束中)
                .thenComparingLong(结界实例::获取创建时刻).thenComparing(结界实例::获取ID));
        for (var instance : saved) 载入实例(instance);
        修正格号计数器();
    }

    /**
     * 写档。
     *
     * <p>地方与事件写在<b>同一份</b> NBT 里，故两者必然同时成功或同时失败。
     * 分开存文件会出现「结界还在但不知道它那块地方长什么样」这种半状态，
     * 而那种状态下结界实例读不回来，里面的人也就送不出来。</p>
     */
    @Override
    protected CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        tag.putLong(结界常量.NBT_下一格, 下一格号);

        tag.put(结界常量.NBT_空间表, 结界空间册.写入空间表());
        tag.put(结界常量.NBT_驻留册, 结界空间册.写入驻留索引());

        ListTag 列表 = new ListTag();
        for (结界实例 实例 : 结界表.values()) {
            列表.add(实例.写入NBT());
        }
        tag.put(结界常量.NBT_结界表, 列表);
        // 成员索引与占用索引都不写：派生数据，读档时重建（见类注释）
        return tag;
    }

    /** 同格只保留一个实例，重复成员保留先登记的归还位置。 */
    private void 载入实例(结界实例 incoming) {
        if (纳入(incoming)) return;
        com.v2t.puellamagi.魔法少女模组.LOGGER.warn("[结界] 合并存档冲突，格号={} 实例={}",
                incoming.获取格号(), incoming.获取ID());
        var existing = 查询占用(incoming.获取格号());
        if (existing == null) existing = 获取结界(incoming.获取ID());
        if (existing != null) {
            for (UUID member : incoming.获取成员集合()) {
                加入成员(existing.获取ID(), member, incoming.获取归还位置(member));
            }
        } else {
            for (UUID member : incoming.获取成员集合()) {
                if (成员索引.containsKey(member)) incoming.移除成员(member);
            }
            纳入(incoming);
        }
        标记已修改();
    }

    /**
     * 保证计数器严格大于<b>已开辟的</b>最大格号。
     *
     * <p>为什么需要：若存档在写入 {@code NBT_下一格} 之前就损坏，或者有人手工
     * 编辑过存档，计数器可能小于某块已存在地方的格号。那时新结界会被开辟到
     * <b>已被占用的地方</b>去，两个结界共用一片空间——这正是分配器坚持
     * 「格号不回收」要避免的事。</p>
     *
     * <h3>为什么只看空间册，不看结界表</h3>
     * 空间册是「地方」的全集：每个结界实例都建立在某块已登记的空间上，
     * 而反过来不成立（驻留款的地方平时没有实例，口袋空间没人在里面时
     * 就是这种状态）。看全集即可覆盖，再遍历一遍结界表是重复劳动。
     *
     * <p>这一点在旧结构下要写成「结界表与驻留册各遍历一次」，且注释里
     * 专门解释了为什么不能只看前者。合并成空间册之后这个陷阱消失了。</p>
     */
    private void 修正格号计数器() {
        long 最大 = -1L;
        for (结界空间 空间 : 结界空间册.获取全部空间()) {
            最大 = Math.max(最大, 空间.获取格号());
        }
        if (下一格号 <= 最大) {
            下一格号 = 最大 + 1L;
            标记已修改();
        }
    }
}
