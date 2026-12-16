package com.v2t.puellamagi.client.phantom;

import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 客户端命运虚影缓存 —— 真实线观察者眼中「已作废的命运态」的客户端镜像
 *
 * <h3>装的是什么</h3>
 * <p>时删后世界本体 = 真实线；命运照常演完的那一份已<b>作废</b>，但仍应呈现给真实线观察者
 * （这正是时删的观感主体：亲眼看着自己被删掉的那段继续走完）。作废内容分两类，本缓存各存一份：</p>
 * <ul>
 *   <li><b>命运身帧</b>：各时删者在命运里该处的位置/朝向/动作 → 由 {@link 命运身驱动器} 生成的半透明载体消费。</li>
 *   <li><b>虚影方块</b>：时删者在命运里改过、真实线并未发生的方块 → 由 {@link 命运方块虚影渲染器}
 *       在渲染阶段画成半透明，<b>不进世界</b>（不挡碰撞、不挡光、不可交互）。</li>
 * </ul>
 *
 * <h3>为什么必须独立于复刻帧同步包的帧表</h3>
 * <p>客户端判「本体是否被帧驱动」看的就是「帧表里有没有我的 UUID」
 * （{@code 客户端复刻管理器.实体是否被控制}）。命运身帧若混进那张表，本体会立刻被命运帧拖回命运位置
 * ——正是此前修好的「时删者位置被拉回」同一病根。故命运身帧走独立包、落独立表，与既有帧通道<b>物理隔离</b>。</p>
 *
 * <p>纯客户端运行时状态，不持久化。唯一写入口 = 命运虚影同步包。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 客户端命运虚影缓存 {

    /** 时删者UUID → 本帧命运帧（命运身位置/朝向/动作来源） */
    private static final Map<UUID, 实体帧数据> 命运身当前帧表 = new HashMap<>();

    /** 时删者UUID → 上一帧命运帧（供平滑插值与动作边沿判定） */
    private static final Map<UUID, 实体帧数据> 命运身上一帧表 = new HashMap<>();

    /**
     * 虚影方块表：位置 → 命运态方块
     *
     * <p>只含「命运态 ≠ 本体态」且命运态<b>非空气</b>的位置。命运里被挖掉的方块（命运态=空气）
     * 无法作为虚影绘制——画不出"一个不存在的方块"，服务端侧已过滤。</p>
     */
    private static final Map<BlockPos, BlockState> 虚影方块表 = new HashMap<>();

    private 客户端命运虚影缓存() {}

    // ==================== 写入（唯一入口：命运虚影同步包） ====================

    /**
     * 整体替换本帧虚影数据
     *
     * <p>整体替换而非增量：服务端每帧发完整快照，避免丢包导致虚影残留在错误位置。
     * 传空表即等于清空（时删/回放结束时服务端发一次空包收尾）。</p>
     *
     * @param 命运身当前帧 各时删者本帧命运帧
     * @param 命运身上一帧 各时删者上一帧命运帧
     * @param 虚影方块     命运态方块表（服务端已过滤空气与无分歧位置）
     */
    public static void 更新(Map<UUID, 实体帧数据> 命运身当前帧,
                            Map<UUID, 实体帧数据> 命运身上一帧,
                            Map<BlockPos, BlockState> 虚影方块) {
        命运身当前帧表.clear();
        命运身上一帧表.clear();
        虚影方块表.clear();

        命运身当前帧表.putAll(命运身当前帧);
        命运身上一帧表.putAll(命运身上一帧);
        虚影方块表.putAll(虚影方块);
    }

    // ==================== 读取 ====================

    /**
     * 当前需要命运身的时删者集合（{@link 命运身驱动器} 按此增删载体）
     */
    public static Set<UUID> 获取命运身UUID集合() {
        return Collections.unmodifiableSet(命运身当前帧表.keySet());
    }

    @Nullable
    public static 实体帧数据 获取命运身当前帧(UUID 时删者UUID) {
        return 命运身当前帧表.get(时删者UUID);
    }

    @Nullable
    public static 实体帧数据 获取命运身上一帧(UUID 时删者UUID) {
        return 命运身上一帧表.get(时删者UUID);
    }

    /**
     * 虚影方块表（只读视图，渲染器遍历用）
     */
    public static Map<BlockPos, BlockState> 获取虚影方块表() {
        return Collections.unmodifiableMap(虚影方块表);
    }

    /**
     * 是否有任何虚影内容（渲染/驱动前的快速短路）
     */
    public static boolean 是否活跃() {
        return !命运身当前帧表.isEmpty() || !虚影方块表.isEmpty();
    }

    // ==================== 清理 ====================

    /**
     * 清除全部（收到空虚影包时、断开连接时调用）
     */
    public static void 清除全部() {
        命运身当前帧表.clear();
        命运身上一帧表.clear();
        虚影方块表.clear();
    }
}
