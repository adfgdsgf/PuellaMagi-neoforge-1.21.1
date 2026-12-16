// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/system/结界实例.java

package com.v2t.puellamagi.kekkai.system;

import com.v2t.puellamagi.kekkai.api.I结界;
import com.v2t.puellamagi.kekkai.api.收束判据;
import com.v2t.puellamagi.kekkai.api.结界坐标系;
import com.v2t.puellamagi.kekkai.api.结界模板;
import com.v2t.puellamagi.kekkai.api.结界阶段;
import com.v2t.puellamagi.kekkai.结界常量;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * <b>一次展开</b>——某块 {@link 结界空间} 此刻正在宿主世界里显现这件事。
 *
 * <h2>它是事件，不是地方（本次重构的核心）</h2>
 * 本类曾经把「一次展开」与「一块地方」混成一个概念，而那是一个
 * <b>只在一半情况下暴露</b>的错误：
 *
 * <ul>
 *   <li>{@linkplain com.v2t.puellamagi.kekkai.api.结界重置策略#每次重置 战斗款}
 *       每次展开都要一块新地方，空间与事件<b>一对一</b>，合并毫无破绽；</li>
 *   <li>{@linkplain com.v2t.puellamagi.kekkai.api.结界重置策略#保留状态 驻留款}
 *       是一块持久存在的地方 + 多次「开门进去」，一对多，合并就撑不住了。</li>
 * </ul>
 *
 * <p>现在的分工：{@link 结界空间} 答「这是哪儿、长什么样、多大」，
 * 本类答「谁开的、开在宿主哪个位置、走到哪个阶段了、里面有谁」。</p>
 *
 * <h2>几何一律转发给空间，本类不留副本</h2>
 * {@code 获取半边长 / 是否竖直循环 / 获取朝向 / 获取结界维度 / 获取结界中心}
 * 全部转发。这不是为了省字段，而是消灭一类<b>无法自愈</b>的失配：
 * 半边长同时决定窗口盒尺寸与鬼打墙的循环周期，若它跟着每次展开走，
 * 驻留款第一次用 40 展开、在 35 格处搭了东西，第二次用 24 展开时
 * 循环面就收到 24 格——地形还在，但永远走不到。
 *
 * <p>转发之后「同一块地方两次展开的几何不同」在结构上不可表达。</p>
 *
 * <h2>它持有什么、不持有什么</h2>
 * 持有：ID、拥有者、空间引用、宿主维度与中心、阶段、成员名单与各成员归还位置。<br>
 * <b>不</b>持有：ServerLevel 引用、玩家实体引用、区块票据、传送面列表、
 * 以及任何空间已经有的几何量。
 *
 * <p>前三者由 {@code 结界管理器} 现取：本对象要被 SavedData 序列化并跨会话存活，
 * 而实体与 Level 引用重启后全部失效——存进字段会得到一堆悬垂引用，
 * 症状是"结界看起来在，但对谁都不起作用"。</p>
 *
 * <p>传送面则是<b>刻意不存</b>的：它们是几个标量的纯函数（见 {@code 面组装器}）。
 * 一旦存成字段，宿主中心移动或阶段推进后就必须记得重算，忘了就得到
 * "看得见窗口但穿不过去"或"窗口停在旧位置"。现算的代价是每 tick 几个向量加法。</p>
 *
 * <h2>为什么归还位置存在这里，而不在玩家能力里</h2>
 * 直觉上"我从哪来"是玩家的属性。但收束时需要<b>遍历全部成员</b>把人送回，
 * 而此刻某些成员可能已离线——离线玩家的 Capability 不在内存中。
 * 存在这一侧，收束只需读自己的表，离线者的位置在他下次登录时兑现。
 *
 * <p>更关键的是"一个人同时属于两个结界"这种非法状态：名单在这一侧时，
 * {@code 结界世界数据} 可以在加入前查全局索引并拒绝，
 * 而分散在各玩家身上就没有单一位置能做这个检查。</p>
 */
public final class 结界实例 implements I结界 {

    // ==================== 身份（不可变） ====================

    /**
     * 这一次展开的 ID。
     *
     * <p>用 UUID 而不是自增 int：它要跨存档持久化，也要在网络包里当键。
     * 自增 int 在"服务端重启后重新分配"时会与客户端残留缓存撞号，
     * 表现为新结界继承了旧结界的渲染状态。</p>
     *
     * <p><b>每次展开都是新 ID</b>，即使是同一块驻留空间的第二次开门。
     * 这是对的：客户端缓存、成员索引、同步包都以它为键，
     * 而"上一次展开的窗口正在消散、这一次已经开始展开"是合法并存的状态，
     * 两者必须能被区分。地方的身份是格号，事件的身份是 UUID，各司其职。</p>
     */
    private final UUID id;

    /** 展开者。可为 {@code null}（命令生成的结界无主）。 */
    @Nullable
    private final UUID 拥有者;

    /**
     * 这次展开显现的是<b>哪块地方</b>。
     *
     * <p>存对象引用而不是格号：格号还要再查一次表，而每次判穿越都要取
     * 半边长与中心。空间对象由 {@code 结界空间册} 持有，生命周期比本对象长，
     * 故这个引用不会悬垂（读档时也是先载空间册再载实例表）。</p>
     */
    private final 结界空间 空间;

    // ==================== 宿主侧（这次开在哪） ====================

    /** 这次展开发生在哪个世界。 */
    private final ResourceKey<Level> 宿主维度;

    /**
     * 宿主世界里的中心（施法点）。
     *
     * <p>可变以支持"跟随施法者移动"的结界。这是<b>唯一</b>与位置有关的可变量，
     * 且只动宿主侧——结界侧的空间中心永远不动（见 {@link #设置宿主中心}）。</p>
     */
    private Vec3 宿主中心;

    /**
     * 坐标系缓存。
     *
     * <p>缓存而非每次新建：它会被<b>批量搬运</b>反复查询（卷入、送回时逐个实体映射），
     * 而 record 构造虽轻，空间中心的计算却要读配置、做除法与取模。
     * 宿主中心一变就失效重建。</p>
     */
    @Nullable
    private 结界坐标系 坐标系缓存;

    // ==================== 状态 ====================

    private 结界阶段 阶段;
    private long 阶段起始时刻;

    /**
     * 这次展开<b>开始</b>的时刻。不可变。
     *
     * <p>与 {@link #阶段起始时刻} 是两个不同的量，且必须两个都存：后者每换一个阶段
     * 就被重置（动画进度要它），而"这个结界已经活了多久"必须跨阶段累计。
     * 用阶段起始去算存续时间的症状是"设了 5 分钟却永远不收束"——
     * 因为每次阶段推进都把计时清零。</p>
     */
    private final long 创建时刻;

    /**
     * 什么条件下自动收束。
     *
     * <p>属于「这次展开」而不是模板：同一款结界可以被不同技能、不同等级用不同代价
     * 开出来（理由见 {@code 收束判据} 类注释）。</p>
     *
     * <p>可变：允许中途改判据（例如技能升级、增益延长持续时间）。
     * 但没有默认值——构造时必须给出，哪怕是 {@code 收束判据#永不()}。
     * 若允许为 null，"忘了设判据"与"故意只手动收束"在代码里长得一模一样，
     * 而前者的后果正是本次要消灭的「结界永久留在存档里」。</p>
     *
     * <p>字段名<b>刻意</b>不叫 {@code 收束判据}：Java 的简单名解析里，字段会
     * 遮蔽同名类型（obscuring），于是 {@link #从NBT读取} 那种静态方法里写
     * {@code 收束判据.从NBT读取(...)} 会被当成"访问非静态字段"而编译失败。
     * 叫 {@code 判据} 则类型名在整个类里始终可用。</p>
     */
    private 收束判据 判据;

    /**
     * 成员 → 他被卷入时所在的位置。
     *
     * <p>用 {@link LinkedHashMap} 而不是 HashMap：收束时按<b>加入顺序</b>送回，
     * 于是"先被卷进来的先出去"。这不是强需求，但顺序稳定让日志可复现，
     * 排查"某人没被送回"时能确定他在序列的哪一步出问题。</p>
     */
    private final Map<UUID, 归还位置> 成员表 = new LinkedHashMap<>();

    /**
     * 一个成员被卷入之前所在的地方。
     *
     * <p>存<b>宿主世界的绝对坐标</b>而非"相对结界中心的偏移"：宿主中心可能移动
     * （跟随型结界），若存相对量，收束时会把人送到中心移动后的新位置去，
     * 表现为"打完一场架，出来时人在几十格之外"。</p>
     *
     * @param 维度 卷入前所在维度（通常是宿主维度，但不保证——跨维度技能可能例外）
     * @param 坐标 卷入前的精确坐标
     */
    public record 归还位置(ResourceKey<Level> 维度, Vec3 坐标) {
    }

    // ==================== 构造 ====================

    private 结界实例(UUID id, @Nullable UUID 拥有者, 结界空间 空间,
                     ResourceKey<Level> 宿主维度, Vec3 宿主中心,
                     结界阶段 阶段, long 阶段起始时刻,
                     long 创建时刻, 收束判据 判据) {
        this.id = id;
        this.拥有者 = 拥有者;
        this.空间 = 空间;
        this.宿主维度 = 宿主维度;
        this.宿主中心 = 宿主中心;
        this.阶段 = 阶段;
        this.阶段起始时刻 = 阶段起始时刻;
        this.创建时刻 = 创建时刻;
        this.判据 = 判据;
    }

    /**
     * 开始一次新的展开。
     *
     * <p>只此一个公开构造入口，且阶段被固定为 {@link 结界阶段#展开中}——
     * 不允许直接造出一个"一开始就闭合"的结界。展开阶段承担着区块预推与成员卷入，
     * 跳过它会得到一个内部空无一物、没人在里面的结界。</p>
     *
     * <p><b>不再接收几何参数</b>（半边长、竖直循环、朝向、模板）：那些是空间的属性，
     * 由 {@code 结界空间册#开辟} 在开辟那一刻定稿。本方法只接收"这次开在哪"。</p>
     *
     * <p>{@code 当前时刻} 同时成为{@linkplain #获取创建时刻 创建时刻}与阶段起始时刻：
     * 展开的那一刻两者本就相同，此后才分道扬镳（一个固定，一个每阶段重置）。</p>
     *
     * @param 判据 什么条件下自动收束。<b>必填</b>，"只能手动收束"请显式传
     *             {@code 收束判据#永不()}——理由见 {@link #判据} 字段说明
     */
    public static 结界实例 新建(UUID id, @Nullable UUID 拥有者, 结界空间 空间,
                                ResourceKey<Level> 宿主维度, Vec3 宿主中心,
                                long 当前时刻, 收束判据 判据) {
        return new 结界实例(id, 拥有者, 空间, 宿主维度, 宿主中心,
                结界阶段.展开中, 当前时刻, 当前时刻, 判据);
    }

    // ==================== 空间（转发） ====================

    /** 这次展开显现的那块地方。 */
    public 结界空间 获取空间() {
        return 空间;
    }

    public long 获取格号() {
        return 空间.获取格号();
    }

    public ResourceLocation 获取模板ID() {
        return 空间.获取模板ID();
    }

    /**
     * 这一次展开的款式——<b>转发给空间</b>。
     *
     * <p>款式属于地方而不属于事件：地形已按它生成，中途"换款式"不会让方块变化，
     * 只会让规则与眼前的地形对不上（例如一个长着剑山的结界突然变成「允许破坏」）。</p>
     */
    public 结界模板 获取模板() {
        return 空间.获取模板();
    }

    /**
     * 结界内部是否允许玩家破坏方块。
     *
     * <p>转发两层（实例 → 空间 → 模板），让调用方（{@code 结界事件} 的
     * BreakEvent 拦截）不必知道空间与模板这两层的存在。</p>
     */
    public boolean 是否允许破坏方块() {
        return 获取模板().允许破坏方块();
    }

    @Override
    public ResourceKey<Level> 获取结界维度() {
        return 空间.获取结界维度();
    }

    @Override
    public double 获取半边长() {
        return 空间.获取半边长();
    }

    @Override
    public boolean 是否竖直循环() {
        return 空间.是否竖直循环();
    }

    @Override
    public Direction 获取朝向() {
        return 空间.获取朝向();
    }

    @Override
    public Vec3 获取结界中心() {
        return 空间.求中心();
    }

    /**
     * 用哪种入口形态——转发到空间的款式。
     *
     * <p>形态属于「这一款结界怎么运作」，是模板的属性。在实例上存副本会让
     * 改了模板的形态之后，已存在的结界仍用旧形态——一种「配置改了却只对新结界生效」
     * 的隐形不一致。</p>
     */
    @Override
    public ResourceLocation 获取入口形态ID() {
        return 获取模板().入口形态ID();
    }

    // ==================== I结界 其余实现 ====================

    @Override
    public UUID 获取ID() {
        return id;
    }

    @Override
    @Nullable
    public UUID 获取拥有者() {
        return 拥有者;
    }

    @Override
    public ResourceKey<Level> 获取宿主维度() {
        return 宿主维度;
    }

    @Override
    public Vec3 获取宿主中心() {
        return 宿主中心;
    }

    @Override
    public 结界坐标系 获取坐标系() {
        结界坐标系 缓存 = 坐标系缓存;
        if (缓存 == null) {
            缓存 = new 结界坐标系(宿主中心, 获取结界中心());
            坐标系缓存 = 缓存;
        }
        return 缓存;
    }

    @Override
    public 结界阶段 获取阶段() {
        return 阶段;
    }

    @Override
    public long 获取阶段起始时刻() {
        return 阶段起始时刻;
    }

    /**
     * 当前阶段的时长——<b>问阶段自己</b>。
     *
     * <p>本类不再有 {@code switch (阶段)}：时长是阶段的属性，
     * 由每个阶段常量在自己那一行声明（见 {@code 结界阶段} 类注释）。
     * 在这里再写一份映射，就意味着新增阶段时要记得回来补一笔，
     * 而漏掉不报错——只表现为"那个阶段一瞬间就过去了"。</p>
     */
    @Override
    public int 获取阶段时长() {
        return 阶段.获取时长();
    }

    // ==================== 收束判据 ====================

    /** 这次展开开始的时刻（宿主世界 gameTime）。 */
    public long 获取创建时刻() {
        return 创建时刻;
    }

    /**
     * 这次展开已经存在了多少 tick（跨阶段累计）。
     *
     * <p>钳到非负：{@code 此刻} 来自宿主世界的 gameTime，而存档被搬到另一个世界
     * 或用命令改过 {@code /time} 之后，它可能比创建时刻还小。此时返回负数会让
     * "已存续 >= 上限" 永远不成立——
     * 症状是"某些结界从此不再收束"，且与时间被改过这件事离得很远。</p>
     */
    public long 求已存续(long 此刻) {
        return Math.max(0L, 此刻 - 创建时刻);
    }

    public 收束判据 获取收束判据() {
        return 判据;
    }

    /**
     * 换一份判据（技能升级、增益延长持续时间）。
     *
     * <p>不合并而是整体替换：合并要定义"两份判据怎么并"，而那有多种合理答案
     * （取并集？取更严的所需满足数？）。整体替换让调用方自己决定，
     * 它手里才有足够信息。</p>
     */
    public void 设置收束判据(收束判据 新判据) {
        this.判据 = 新判据;
    }

    // ==================== 状态变更（仅 结界管理器 可调用） ====================

    /**
     * 移动宿主中心（跟随型结界）。
     *
     * <p><b>只改宿主侧</b>，空间中心不动。这正是无缝的要求——结界内部的人与地形
     * 都活在空间坐标里，若空间跟着动，里面的一切都得同步搬运。
     * 于是"宿主中心移动"在外部表现为那组窗口面整体平移，内部则毫无感觉。</p>
     */
    public void 设置宿主中心(Vec3 新中心) {
        this.宿主中心 = 新中心;
        // 坐标系含宿主中心，必须失效，否则映射会一直用旧中心
        this.坐标系缓存 = null;
    }

    /**
     * 切换阶段并重置计时。
     *
     * <p>时刻由调用方传入而不是内部取 {@code level.getGameTime()}：
     * 本类不持有 Level（见类注释），且让时刻显式传入使"用的是哪个时钟"
     * 在调用点一目了然——本项目在护盾受击上吃过跨时钟相减的亏。</p>
     */
    public void 设置阶段(结界阶段 新阶段, long 当前时刻) {
        this.阶段 = 新阶段;
        this.阶段起始时刻 = 当前时刻;
    }

    /**
     * 若当前过渡阶段已走完，返回它<b>应该</b>进入的下一阶段；否则返回 {@code null}。
     *
     * <p>后继由 {@link 结界阶段#获取后继()} 给出，本类不再列举——
     * 推进链是阶段自己的属性（见那个枚举的类注释）。</p>
     *
     * <p>只做判断不做改动：进入下一阶段往往伴随副作用（消散要发包、收束要送人），
     * 那些需要 Level 与玩家，属于 {@code 结界管理器} 的领域。
     * 本方法把"该不该推进"这条纯逻辑留在数据自己身上，于是判断条件只有一处。</p>
     */
    @Nullable
    public 结界阶段 求应推进到的阶段(long 当前时刻) {
        if (!阶段.是过渡阶段()) {
            return null;
        }
        int 时长 = 获取阶段时长();
        if (时长 <= 0 || 当前时刻 - 阶段起始时刻 < 时长) {
            return null;
        }
        return 阶段.获取后继();
    }

    // ==================== 成员 ====================

    /**
     * 登记一名成员及其归还位置。
     *
     * @return {@code false} 表示此人已在名单里（重复卷入），调用方应视为无操作。
     *         返回布尔而不是静默覆盖：覆盖会把他<b>真正</b>的归还位置换成
     *         "结界内的某个坐标"，收束时就再也送不回原处了。
     */
    public boolean 加入成员(UUID 成员, 归还位置 归还) {
        if (成员表.containsKey(成员)) {
            return false;
        }
        成员表.put(成员, 归还);
        return true;
    }

    /**
     * 移出成员并返回他的归还位置。
     *
     * @return 归还位置；此人不在名单时返回 {@code null}
     */
    @Nullable
    public 归还位置 移除成员(UUID 成员) {
        return 成员表.remove(成员);
    }

    public boolean 含有成员(UUID 成员) {
        return 成员表.containsKey(成员);
    }

    @Nullable
    public 归还位置 获取归还位置(UUID 成员) {
        return 成员表.get(成员);
    }

    /** 成员快照（不可修改）。遍历送人时用它，避免边遍历边删的并发修改。 */
    public Set<UUID> 获取成员集合() {
        return Collections.unmodifiableSet(成员表.keySet());
    }

    public int 获取成员数() {
        return 成员表.size();
    }

    // ==================== 持久化 ====================

    /**
     * 写入 NBT。
     *
     * <p>只写<b>事件</b>的部分。几何与款式不写——那些在空间表里，
     * 本条只存格号作为指针。这消灭了旧结构里"实例与格册各存一份模板 ID"
     * 的重复，而重复的两份一旦不一致，地形与规则就会对不上。</p>
     *
     * <p>键名全部来自 {@code 结界常量}：改键名等于弃档，故必须只有一处可改。</p>
     */
    public CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID(结界常量.NBT_ID, id);
        if (拥有者 != null) {
            tag.putUUID(结界常量.NBT_拥有者, 拥有者);
        }
        // 指向空间表里的那块地方
        tag.putLong(结界常量.NBT_格号, 空间.获取格号());
        tag.putString(结界常量.NBT_宿主维度, 宿主维度.location().toString());
        tag.putDouble(结界常量.NBT_宿主中心X, 宿主中心.x);
        tag.putDouble(结界常量.NBT_宿主中心Y, 宿主中心.y);
        tag.putDouble(结界常量.NBT_宿主中心Z, 宿主中心.z);
        tag.putString(结界常量.NBT_阶段, 阶段.获取序列化名());
        tag.putLong(结界常量.NBT_阶段起始, 阶段起始时刻);
        tag.putLong(结界常量.NBT_创建时刻, 创建时刻);
        tag.put(结界常量.NBT_收束判据, 判据.写入NBT());

        ListTag 成员 = new ListTag();
        for (Map.Entry<UUID, 归还位置> e : 成员表.entrySet()) {
            CompoundTag 项 = new CompoundTag();
            项.putUUID(结界常量.NBT_ID, e.getKey());
            项.putString(结界常量.NBT_归还维度, e.getValue().维度().location().toString());
            项.putDouble(结界常量.NBT_归还X, e.getValue().坐标().x);
            项.putDouble(结界常量.NBT_归还Y, e.getValue().坐标().y);
            项.putDouble(结界常量.NBT_归还Z, e.getValue().坐标().z);
            成员.add(项);
        }
        tag.put(结界常量.NBT_成员表, 成员);
        return tag;
    }

    /**
     * 从 NBT 还原。
     *
     * <p><b>必须在空间册载入之后</b>调用：本条只存格号，空间本体要去那张表里查。
     * 顺序由 {@code 结界世界数据#从NBT加载} 保证。</p>
     *
     * <p>查不到空间就返回 {@code null}（调用方跳过该条）：一次展开若不知道自己
     * 显现的是哪块地方，它算不出任何一张面，也不知道该把人往哪送。
     * 留着它只会让 tick 每轮都去处理一个无法回答任何问题的对象。</p>
     *
     * <p>阶段走 {@code 结界阶段#由序列化名}，它对未知值有安全兜底。
     * 不抛异常是刻意的：一条读坏不该连带整份 SavedData 加载失败。</p>
     *
     * @return 还原出的实例；缺少必要字段或空间不存在时返回 {@code null}
     */
    @Nullable
    public static 结界实例 从NBT读取(CompoundTag tag) {
        if (!tag.hasUUID(结界常量.NBT_ID)) {
            return null;
        }
        结界空间 空间 = 结界空间册.查(tag.getLong(结界常量.NBT_格号));
        if (空间 == null) {
            return null;
        }
        ResourceKey<Level> 宿主维度 = 解析维度(tag.getString(结界常量.NBT_宿主维度));
        if (宿主维度 == null) {
            return null;
        }

        long 阶段起始 = tag.getLong(结界常量.NBT_阶段起始);

        结界实例 实例 = new 结界实例(
                tag.getUUID(结界常量.NBT_ID),
                tag.hasUUID(结界常量.NBT_拥有者) ? tag.getUUID(结界常量.NBT_拥有者) : null,
                空间,
                宿主维度,
                new Vec3(
                        tag.getDouble(结界常量.NBT_宿主中心X),
                        tag.getDouble(结界常量.NBT_宿主中心Y),
                        tag.getDouble(结界常量.NBT_宿主中心Z)),
                结界阶段.由序列化名(tag.getString(结界常量.NBT_阶段)),
                阶段起始,
                // 缺键（本字段之前的存档）时回落到阶段起始，而不是 0：
                // 0 会让"已存续"变成整个世界的 gameTime，于是老结界一读回来
                // 就满足任何持续时间条件、当帧收束。回落到阶段起始最坏是
                // 少算了前几个阶段的那几百 tick，观感上无从察觉。
                tag.contains(结界常量.NBT_创建时刻) ? tag.getLong(结界常量.NBT_创建时刻) : 阶段起始,
                收束判据.从NBT读取(tag.getCompound(结界常量.NBT_收束判据)));

        ListTag 成员 = tag.getList(结界常量.NBT_成员表, Tag.TAG_COMPOUND);
        for (int i = 0; i < 成员.size(); i++) {
            CompoundTag 项 = 成员.getCompound(i);
            if (!项.hasUUID(结界常量.NBT_ID)) {
                continue;
            }
            ResourceKey<Level> 归还维度 = 解析维度(项.getString(结界常量.NBT_归还维度));
            if (归还维度 == null) {
                // 归还维度不存在（例如那个维度来自已卸载的 mod）：跳过此人。
                // 他会在登录时因"不在任何结界名单里"而被当作自由人，
                // 好过被送进一个不存在的维度。
                continue;
            }
            实例.成员表.put(项.getUUID(结界常量.NBT_ID), new 归还位置(归还维度, new Vec3(
                    项.getDouble(结界常量.NBT_归还X),
                    项.getDouble(结界常量.NBT_归还Y),
                    项.getDouble(结界常量.NBT_归还Z))));
        }
        return 实例;
    }

    /**
     * 维度 ID 字符串 → ResourceKey。
     *
     * <p>用 {@code tryParse} 而非 {@code new ResourceLocation}：后者对非法字符串抛异常，
     * 而存档里的字符串是不可信输入（可能被手改、可能来自旧版本）。</p>
     */
    @Nullable
    private static ResourceKey<Level> 解析维度(String 维度ID) {
        if (维度ID == null || 维度ID.isEmpty()) {
            return null;
        }
        ResourceLocation 位置 = ResourceLocation.tryParse(维度ID);
        return 位置 == null ? null : ResourceKey.create(Registries.DIMENSION, 位置);
    }

    @Override
    public String toString() {
        return "结界实例{id=" + id
                + ", 空间=" + 空间
                + ", 阶段=" + 阶段.获取序列化名()
                + ", 宿主=" + 宿主维度.location()
                + ", 判据=" + 判据.描述()
                + ", 成员数=" + 成员表.size() + "}";
    }
}
