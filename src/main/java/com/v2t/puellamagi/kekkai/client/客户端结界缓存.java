// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/client/客户端结界缓存.java

package com.v2t.puellamagi.kekkai.client;

import com.v2t.puellamagi.kekkai.api.结界快照;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端已知的结界（纯客户端运行时数据，不持久化）。
 *
 * <h2>为什么客户端要知道结界</h2>
 * 只为了两件视觉事：<b>外侧窥视窗口</b>与<b>消散特效</b>。所有判定
 * （能不能进、越界怎么办、伤害归谁）一律服务端算，客户端拿到的只是
 * "在那个位置、那个大小、那个阶段有一个结界"。
 *
 * <h2>为什么用 ConcurrentHashMap</h2>
 * 写在网络线程转主线程后的 {@code enqueueWork} 里（主线程），
 * 读在<b>渲染线程</b>（{@code RenderLevelStageEvent}）。两者不是同一个线程，
 * 且渲染每帧都读。用普通 HashMap 在扩容瞬间被读会得到结构损坏的表
 * ——症状是渲染线程偶发 NPE 或死循环，且极难复现。
 *
 * <p>不用加锁的原因：这里没有"读-改-写"的复合操作，每次都是整条替换，
 * ConcurrentHashMap 的原子 put/remove 已经足够。</p>
 *
 * <h2>为什么按维度分组</h2>
 * 渲染时只关心"玩家当前所在维度里的结界"。若不分组，每帧都要遍历
 * 全部结界再逐个比维度——结界数量通常很少，这点开销无所谓，
 * 但分组后还顺带解决了另一件事：{@link #清除维度} 让"切换维度时清掉
 * 不再相关的窥视窗口"成为一次 O(1) 的操作，而不必扫全表。
 */
public final class 客户端结界缓存 {

    private 客户端结界缓存() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /** 结界ID → 快照（主表）。 */
    private static final Map<UUID, 结界快照> 表 = new ConcurrentHashMap<>();

    /**
     * 玩家<b>自己</b>当前所属的结界 ID。
     *
     * <p>单独存一个字段而不是从 {@link #表} 里找，是因为"我在不在结界里"
     * 决定了要不要画窥视窗口——身处结界<b>内部</b>的人不该看到自己那个
     * 结界的窗（他已经在里面了，窗会糊在脸上）。这个判断每帧都做，
     * 且答案与结界几何无关，故独立成一个字段。</p>
     *
     * <p>{@code volatile}：主线程写、渲染线程读。</p>
     */
    private static volatile UUID 自身所属结界 = null;

    // ==================== 写入（主线程） ====================

    /**
     * 加入或整条替换一个结界。
     *
     * <p>整条替换而不是就地改字段：快照是 record（不可变），
     * 替换是原子的，渲染线程绝不会读到"阶段已换、起始时刻未换"的中间态。</p>
     */
    public static void 更新(结界快照 快照) {
        表.put(快照.id(), 快照);
    }

    /** 移除一个结界（收束完毕）。 */
    public static void 移除(UUID 结界ID) {
        表.remove(结界ID);
        // 自己所属的那个结界消失了，归属也要清——否则会永久认为"我在结界里"，
        // 于是自己那个结界的窥视窗口再也不画，而它已经是别人的窗了。
        if (结界ID.equals(自身所属结界)) {
            自身所属结界 = null;
        }
    }

    /**
     * 清空全部。
     *
     * <p>必须在<b>断开连接</b>时调用。不清的话，重连到另一个存档后
     * 旧结界仍留在表里，会在新世界的对应坐标画出凭空的窥视窗口。</p>
     */
    public static void 清除全部() {
        表.clear();
        自身所属结界 = null;
    }

    /** 清掉某维度的全部结界（离开该维度时）。 */
    public static void 清除维度(ResourceKey<Level> 维度) {
        表.values().removeIf(快照 -> 快照.宿主维度().equals(维度));
    }

    /**
     * 记录"我现在在哪个结界里"。
     *
     * @param 结界ID 结界 ID；{@code null} 表示已不在任何结界内
     */
    public static void 设置自身所属(UUID 结界ID) {
        自身所属结界 = 结界ID;
    }

    // ==================== 读取（渲染线程） ====================

    public static 结界快照 获取(UUID 结界ID) {
        return 表.get(结界ID);
    }

    public static UUID 获取自身所属() {
        return 自身所属结界;
    }

    /** 我此刻是否身处某个结界内部。 */
    public static boolean 自身在结界内() {
        return 自身所属结界 != null;
    }

    /**
     * 取出<b>此刻应当绘制窥视窗口</b>的结界。
     *
     * <p>把筛选条件收在这里而不是让渲染器自己判，是因为这套条件有三条且
     * 每条都有独立理由，散落在渲染代码里迟早会漏掉一条：</p>
     * <ol>
     *   <li>阶段允许窥视——闭合后完全隔绝，这是需求的核心</li>
     *   <li>宿主维度是玩家当前所在维度——别的维度的结界不该出现在眼前</li>
     *   <li>不是玩家自己所属的那个——他已经在里面，窗会糊在脸上</li>
     * </ol>
     *
     * @param 当前维度 玩家当前所在维度
     * @return 可绘制窥视窗口的结界列表（可能为空）
     */
    public static List<结界快照> 求可窥视结界(ResourceKey<Level> 当前维度) {
        List<结界快照> 结果 = new ArrayList<>();
        UUID 自身 = 自身所属结界;
        for (结界快照 快照 : 表.values()) {
            if (!快照.阶段().外侧可窥视()) {
                continue;
            }
            if (!快照.宿主维度().equals(当前维度)) {
                continue;
            }
            if (自身 != null && 自身.equals(快照.id())) {
                continue;
            }
            结果.add(快照);
        }
        return 结果;
    }

    /** 全部结界（调试用）。 */
    public static Collection<结界快照> 获取全部() {
        return 表.values();
    }

    public static int 获取数量() {
        return 表.size();
    }
}
