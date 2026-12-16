// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/client/结界区块存储.java

package com.v2t.puellamagi.kekkai.client;

import com.v2t.puellamagi.PuellaMagi;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 客户端区块存储的替换实现：<b>用 Map 存，不受视距范围限制</b>。
 *
 * <h2>为什么必须换掉原版那一套</h2>
 * 原版 {@link ClientChunkCache} 内部是一个<b>以玩家为中心的二维环形数组</b>，
 * 索引由 {@code (x - viewCenterX)} 取模得出。它有一个隐含前提：
 * <b>客户端只会持有玩家附近的区块</b>。这个前提对原版成立，因为原版世界观里
 * 玩家只可能在一个维度、一个位置。
 *
 * <p>结界系统把这个前提打破了。结界格子位于结界维度里 {@code 格间距 × 格号} 处
 * （默认 4096 的整数倍），而新建的 {@code ClientLevel} 其视图中心是 (0,0)。
 * 于是服务端推过来的结界区块<b>全部落在视距范围之外</b>，原版会
 * {@code isValidChunk} 判定失败、打一条 warning、然后把整个区块丢掉。</p>
 *
 * <h3>这一处如何同时造成三个看起来毫不相干的症状</h3>
 * <ol>
 *   <li><b>进去纯黑</b>——区块全被丢弃，结界世界真的空无一物。渲染管线没有问题，
 *       它忠实地画出了一个空世界。这是最误导人的一点：唯一的观测结果（黑屏）
 *       指向的是错误的子系统。</li>
 *   <li><b>走不动、不下落、虚空不掉血</b>——{@code LocalPlayer#tick} 里有一道
 *       "所在区块未加载则不跑物理"的门槛（原版用它避免玩家在区块到达前掉进虚空）。
 *       区块永远到不了，于是物理永远不跑。表现成"以极缓慢速度移动"，
 *       因为只剩服务端的位置同步在把人一点点拖过去。</li>
 *   <li><b>出来只剩天空、Y 卡在负数</b>——服务端搬完人会发
 *       {@code SetChunkCacheCenter}（结界坐标）。原版的
 *       {@code updateViewCenter} 会顺手把<b>新中心视距外的区块全部丢弃</b>，
 *       而这个包作用在宿主世界的数组上时，宿主的区块就被整片清空了。
 *       且服务端认为客户端早就有那些区块，不会重发——不可自愈，只能重进。</li>
 * </ol>
 *
 * <h2>本类的做法</h2>
 * 换成 {@code Long2ObjectOpenHashMap}：键是 {@code ChunkPos#toLong}，
 * 与坐标绝对值无关，多远都存得下。同时把
 * {@link #updateViewCenter} 与 {@link #updateViewRadius} 变成<b>空操作</b>——
 * 区块的卸载不再依赖"离中心多远"这条隐式规则，而是<b>只</b>由服务端显式发来的
 * {@code ForgetLevelChunk} 包驱动（走 {@link #drop}）。
 *
 * <p>这一步换来的是"卸载时机由唯一一个显式来源决定"：原本有两条并行的卸载路径
 * （显式包 + 数组的隐式挤出），而后者在多世界下会误伤。</p>
 *
 * <h2>为什么要两份 Map</h2>
 * 区块查询绝大多数来自主线程（tick 与收包），但渲染线程在编译区块网格时也会读。
 * 若共用一份并全程加锁，主线程每次方块查询都要过一次锁竞争；
 * 若不加锁，则渲染线程可能读到正在 rehash 的表，表现为偶发且无法复现的崩溃。
 *
 * <p>故主线程独占一份（无锁），另开一份给其它线程（加锁）。两份内容始终一致，
 * 因为所有<b>写入</b>都经 {@link #改写(Consumer)} 同时改两份，
 * 且写入只允许在主线程发生。</p>
 */
public class 结界区块存储 extends ClientChunkCache {

    /** 主线程专用，不加锁。 */
    private final Long2ObjectOpenHashMap<LevelChunk> 主线程表 = new Long2ObjectOpenHashMap<>();

    /** 其它线程读这一份，加锁。 */
    private final Long2ObjectOpenHashMap<LevelChunk> 他线程表 = new Long2ObjectOpenHashMap<>();

    /**
     * 本存储所属的世界。
     *
     * <p>自己存一份而不是用父类那个同名字段：父类字段的可见性属于原版内部实现，
     * 版本间可能收紧。多存一个引用的代价可以忽略，换来的是不依赖那份可见性。</p>
     */
    private final ClientLevel 世界;

    /**
     * 记下主线程是谁。
     *
     * <p>用于断言"写入只在主线程发生"——这是两份 Map 一致性的前提。
     * 不做断言的话，某处误在网络线程写入会让两份表静默分叉，
     * 症状是"某些区块在渲染里存在、在逻辑里不存在"。</p>
     */
    private final Thread 主线程;

    /**
     * @param 世界     所属世界
     * @param 加载距离 只传给父类构造。父类那个二维数组本类完全不用，
     *                 故这里刻意传 1 把它缩到最小——留着它只是为了让
     *                 {@code getChunk(..., create=true)} 时还能从父类拿到那个
     *                 共用的空区块对象，不必自己造一个。
     */
    public 结界区块存储(ClientLevel 世界, int 加载距离) {
        super(世界, 1);
        this.世界 = 世界;
        this.主线程 = Thread.currentThread();
    }

    // ==================== 读写 ====================

    /**
     * 按当前线程选表读取。
     *
     * <p>不区分线程直接读主线程表会在渲染线程编译区块时踩到并发修改。</p>
     */
    private <T> T 读取(Function<Long2ObjectOpenHashMap<LevelChunk>, T> 逻辑) {
        if (Thread.currentThread() == 主线程) {
            return 逻辑.apply(主线程表);
        }
        synchronized (他线程表) {
            return 逻辑.apply(他线程表);
        }
    }

    /**
     * 同时改两份表。<b>只允许主线程调用。</b>
     */
    private void 改写(Consumer<Long2ObjectOpenHashMap<LevelChunk>> 逻辑) {
        if (Thread.currentThread() != 主线程) {
            // 不抛异常而是记错并照样执行：抛出会打断收包流程，
            // 而此时数据已经反序列化完毕，丢掉它比表暂时不一致更糟。
            PuellaMagi.LOGGER.error("[结界] 区块表在非主线程被写入，线程={}",
                    Thread.currentThread().getName());
        }
        逻辑.accept(主线程表);
        synchronized (他线程表) {
            逻辑.accept(他线程表);
        }
    }

    // ==================== 覆盖原版行为 ====================

    @Override
    @Nullable
    public LevelChunk getChunk(int x, int z, ChunkStatus 状态, boolean 缺省创建) {
        LevelChunk 区块 = 读取(表 -> 表.get(ChunkPos.asLong(x, z)));
        if (区块 != null) {
            return 区块;
        }
        // 交给父类只为拿它那个共用的空区块实例（父类表里始终是空的，
        // 故它必然走"返回空区块"那条分支）。自己 new 一个空区块需要
        // 造 Holder<Biome>，那是可以避免的额外耦合。
        return 缺省创建 ? super.getChunk(x, z, 状态, true) : null;
    }

    @Override
    public void drop(ChunkPos 坐标) {
        long 键 = 坐标.toLong();
        LevelChunk 区块 = 主线程表.get(键);
        if (区块 == null) {
            return;
        }
        改写(表 -> 表.remove(键));
        世界.unload(区块);
    }

    @Override
    public LevelChunk replaceWithPacketData(
            int x, int z,
            FriendlyByteBuf 缓冲, CompoundTag 附加,
            Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> 方块实体回调) {

        long 键 = ChunkPos.asLong(x, z);
        LevelChunk 区块 = 主线程表.get(键);

        if (区块 == null) {
            区块 = new LevelChunk(世界, new ChunkPos(x, z));
            装载(缓冲, 附加, 区块, 方块实体回调);
            LevelChunk 待放入 = 区块;
            改写(表 -> 表.put(键, 待放入));
        } else {
            // 已有则原地覆盖。不能换成新对象：方块实体与光照都挂在旧对象上，
            // 换对象会让它们失去引用，表现为"重新收到区块后箱子等方块实体消失"。
            装载(缓冲, 附加, 区块, 方块实体回调);
        }

        世界.onChunkLoaded(new ChunkPos(x, z));
        return 区块;
    }

    /**
     * 反序列化区块内容。
     *
     * <p>单独拎出来是为了把异常包上维度与坐标：原版那条异常只说"解析失败"，
     * 在多世界下无从判断是哪个维度的哪一块——而这恰恰是唯一有用的信息。</p>
     */
    private void 装载(FriendlyByteBuf 缓冲, CompoundTag 附加, LevelChunk 区块,
                      Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> 回调) {
        try {
            区块.replaceWithPacketData(缓冲, 附加, 回调);
        } catch (Exception e) {
            PuellaMagi.LOGGER.error("[结界] 区块反序列化失败 维度={} 区块={}",
                    世界.dimension().location(), 区块.getPos(), e);
            throw e;
        }
    }

    @Override
    public void replaceBiomes(int x, int z, FriendlyByteBuf 缓冲) {
        LevelChunk 区块 = 主线程表.get(ChunkPos.asLong(x, z));
        if (区块 == null) {
            PuellaMagi.LOGGER.warn("[结界] 收到不存在区块的群系更新 维度={} {},{}",
                    世界.dimension().location(), x, z);
            return;
        }
        区块.replaceBiomes(缓冲);
    }

    /**
     * 空操作——本存储没有"视图中心"这个概念。
     *
     * <p><b>这是本类存在的核心理由之一。</b>原版此方法会把新中心视距外的区块
     * 全部丢弃；而服务端在玩家切维度时发来的中心是<b>另一个维度</b>的坐标，
     * 落到当前世界的数组上就是一次全量清空（症状：出来之后只剩天空盒）。</p>
     *
     * <p>不做丢弃并不会让区块无限堆积：服务端离开视距时会显式发
     * {@code ForgetLevelChunk}，走 {@link #drop}。卸载因此有了唯一来源。</p>
     */
    @Override
    public void updateViewCenter(int x, int z) {
        // 故意留空
    }

    /** 同样空操作，理由见 {@link #updateViewCenter}。 */
    @Override
    public void updateViewRadius(int 半径) {
        // 故意留空
    }

    @Override
    public int getLoadedChunksCount() {
        return 读取(Long2ObjectOpenHashMap::size);
    }

    @Override
    public String gatherStats() {
        // F3 调试屏会显示它。标上来源，便于一眼确认替换是否生效——
        // 若这里还显示原版文案，说明 Mixin 没挂上。
        return "Client Chunks (结界) " + getLoadedChunksCount();
    }

    // ==================== 对外 ====================

    /**
     * 拷一份当前区块列表。
     *
     * <p>返回拷贝而不是内部表的视图：调用方（例如调试命令、批量刷新）
     * 遍历期间很可能触发区块加载或卸载，直接给视图会 ConcurrentModification。</p>
     */
    public List<LevelChunk> 复制区块列表() {
        return 读取(表 -> Arrays.asList(表.values().toArray(new LevelChunk[0])));
    }
}
