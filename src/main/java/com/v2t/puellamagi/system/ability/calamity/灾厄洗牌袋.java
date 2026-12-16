// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/灾厄洗牌袋.java

package com.v2t.puellamagi.system.ability.calamity;

import com.v2t.puellamagi.api.calamity.I灾厄事件;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 灾厄洗牌袋（不放回抽样 · 算法层）
 *
 * <h2>解决什么</h2>
 * 让同一目标在"当前能触发的这批灾厄"里<b>不重复</b>地吃完一轮，才重新洗——
 * 即扑克式"洗牌袋(shuffle bag)"：抽过的放一边，抽空了才重洗。避免连续吃到同一种灾厄。
 *
 * <h2>核心规则（甲模型 · 做法②）</h2>
 * 候选池是<b>动态</b>的（门槛≤当前强度的全体，随强度伸缩），但"抽空"的判定基准是
 * <b>当前这一刻的候选池</b>，不是全局：
 * <pre>
 *   候选 = 注册表.收集候选(当前强度)          // 动态池
 *   未用 = 候选 − 该目标已用记录
 *   若 未用 为空（当前池都吃过了）：
 *       从已用记录里"只移除当前候选池这部分"（做法②：别档进度保留，不串味）
 *       未用 = 候选                           // 重新满血
 *   抽中 = 按权重抽(未用)
 *   记录 抽中 为已用
 * </pre>
 * 这样无论玩家在哪档、走近又走远，"眼下能抽的"永远抽得到，不会出现"回到低强度后没灾厄"
 * 的死局；且重置只动当前池、不抹高强度档已走的进度（各档进度互不打断）。
 *
 * <h2>职责边界（高内聚低耦合）</h2>
 * 本类<b>只管"抽哪个 + 何时重洗"的算法</b>：
 * <ul>
 *     <li>候选与权重 → 委托 {@link 灾厄事件注册表}（收集候选 / 按权重抽两块积木）</li>
 *     <li>已用记录的存取 → 委托 {@link 灾厄洗牌袋世界数据}（持久化容器）</li>
 * </ul>
 * 调度器只调本类 {@link #抽取}，不知道"不放回"细节；注册表不知道"已用"；数据层不知道"算法"。
 * 三者各司其职，新增灾厄无需改动本类。
 */
public final class 灾厄洗牌袋 {

    private 灾厄洗牌袋() {}

    /**
     * 为某目标按"不放回"规则抽取一个本次该发作的灾厄
     *
     * @param 目标         被标记目标（袋子按目标 UUID 归属）
     * @param level        所在维度
     * @param 强度         当前灾厄强度（0~1，决定候选池范围）
     * @param 时停冻结中   是否处于时停冻结（决定是否只筛"时停中可发生"的灾厄）
     * @param random       随机源
     * @return 抽中的灾厄；当前候选池为空（无任何可触发灾厄）时返回 {@code null}
     */
    public static I灾厄事件 抽取(LivingEntity 目标, ServerLevel level, float 强度,
                                boolean 时停冻结中, RandomSource random) {
        if (目标 == null || level == null) return null;
        MinecraftServer server = level.getServer();
        if (server == null) return null;

        // 1) 当前动态候选池（门槛≤强度 + 情境/时停/权重过滤），尚未去重
        List<I灾厄事件> 候选 = 灾厄事件注册表.收集候选(目标, level, 强度, 时停冻结中);
        if (候选.isEmpty()) return null; // 当前情境无任何可触发灾厄 → 休眠

        UUID 目标UUID = 目标.getUUID();
        灾厄洗牌袋世界数据 数据 = 灾厄洗牌袋世界数据.获取(server);
        Set<ResourceLocation> 已用 = 数据.获取已用(目标UUID);

        // 2) 候选 − 已用 = 未用
        List<I灾厄事件> 未用 = new ArrayList<>(候选.size());
        for (I灾厄事件 灾厄 : 候选) {
            if (!已用.contains(灾厄.获取ID())) 未用.add(灾厄);
        }

        // 3) 当前池全部吃过 → 做法②重置：只从已用记录里移除"当前候选池"这部分，别档保留
        if (未用.isEmpty()) {
            Set<ResourceLocation> 当前池ID = new HashSet<>();
            for (I灾厄事件 灾厄 : 候选) 当前池ID.add(灾厄.获取ID());
            数据.移除若干(目标UUID, 当前池ID);
            未用 = 候选; // 重新满血（整池都可再抽）
        }

        // 4) 在未用里均匀抽（权重已废弃）
        I灾厄事件 抽中 = 灾厄事件注册表.均匀抽(未用, random);
        if (抽中 == null) return null;

        // 5) 记账：本次抽中的标记为"已发作过"
        数据.记录已用(目标UUID, 抽中.获取ID());
        return 抽中;
    }

    /**
     * 清空某目标的洗牌进度（目标标记被全部清除时联动调用）
     *
     * <p>实现"取消标记再重新标记 = 重新洗牌"：袋子随标记一起消失，重标即空袋新洗。</p>
     */
    public static void 清空(MinecraftServer server, UUID 目标UUID) {
        if (server == null || 目标UUID == null) return;
        灾厄洗牌袋世界数据.获取(server).清空袋子(目标UUID);
    }
}
