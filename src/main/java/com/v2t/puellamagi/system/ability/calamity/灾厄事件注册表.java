// 文件路径: src/main/java/com/v2t/puellamagi/system/calamity/灾厄事件注册表.java

package com.v2t.puellamagi.system.ability.calamity;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.calamity.I灾厄事件;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 灾厄事件注册表
 *
 * 管理所有"主动型"灾厄的注册与均匀抽取。
 * 抽取流程（调度器调用）：启用过滤 → 适用场景(PVP/PVE)过滤 → 强度门槛过滤 → 情境过滤 → 时停过滤 → 均匀随机。
 *
 * 抽取改为<b>均匀随机</b>（权重已废弃）：洗牌袋（不放回）下长期频率被拉平，权重失去意义，
 * 灾厄改用 {@code 是否启用()} 开关参与/退出，用 {@code 适用场景()} 声明 PVP/PVE 适配。
 *
 * 解耦核心：新增一种灾厄 = 实现 I灾厄事件 + 在此注册一行，调度器零改动。
 * 被动型灾厄（如 AOE反噬）不注册在此，由各自的事件监听驱动。
 */
public final class 灾厄事件注册表 {

    private 灾厄事件注册表() {}

    // 用 LinkedHashMap 保持注册顺序，便于调试可读
    private static final Map<ResourceLocation, I灾厄事件> 注册表 = new LinkedHashMap<>();

    /**
     * 注册一种主动型灾厄
     */
    public static void 注册(I灾厄事件 灾厄) {
        if (灾厄 == null) return;
        ResourceLocation id = 灾厄.获取ID();
        if (注册表.containsKey(id)) {
            PuellaMagi.LOGGER.warn("灾厄事件 {} 已存在，将被覆盖", id);
        }
        注册表.put(id, 灾厄);
        PuellaMagi.LOGGER.debug("注册灾厄事件: {}", id);
    }

    public static int 获取数量() {
        return 注册表.size();
    }

    /**
     * 按当前情境抽取一个可发作的灾厄
     *
     * @param 目标         被标记的实体
     * @param level        所在维度
     * @param 强度         当前灾厄强度（0~1，由距离换算）
     * @param 时停冻结中   目标是否处于时停冻结状态（决定是否只筛"时停中可发生"的灾厄）
     * @param random       随机源
     * @return 抽中的灾厄；无可用灾厄返回 null
     */
    public static I灾厄事件 抽取(LivingEntity 目标, ServerLevel level, float 强度,
                                boolean 时停冻结中, RandomSource random) {
        return 均匀抽(收集候选(目标, level, 强度, 时停冻结中), random);
    }

    /**
     * 收集当前情境下"能触发"的全部候选灾厄（只过滤，不抽取）
     *
     * <p>过滤维度：是否启用 / 适用场景(PVP-PVE) / 强度门槛 / 时停 / 情境。返回的是<b>动态候选池</b>
     * （门槛≤当前强度且适配当前目标的全体），随强度伸缩。本方法<b>不做不放回去重</b>——
     * 去重/重置由 {@link 灾厄洗牌袋} 在拿到本列表后处理，职责分离。</p>
     *
     * @return 候选灾厄列表（可能为空）
     */
    public static List<I灾厄事件> 收集候选(LivingEntity 目标, ServerLevel level, float 强度,
                                          boolean 时停冻结中) {
        List<I灾厄事件> 候选 = new ArrayList<>();
        for (I灾厄事件 灾厄 : 注册表.values()) {
            // 1) 启用开关（服主禁用 → 永不参与）
            if (!灾厄.是否启用()) continue;
            // 2) 适用场景：PVP/PVE 与目标类型匹配
            if (!灾厄.适用场景().适用于(目标)) continue;
            // 3) 强度门槛
            if (强度 < 灾厄.最低触发强度()) continue;
            // 4) 时停过滤
            if (时停冻结中 && !灾厄.时停中可发生()) continue;
            // 5) 情境过滤
            if (!灾厄.是否可发生(目标, level)) continue;
            候选.add(灾厄);
        }
        return 候选;
    }

    /**
     * 从给定候选列表里均匀随机抽一个（权重已废弃，等概率）
     *
     * <p>洗牌袋会先把"已用"从候选里剔除再调本方法，从而实现不放回的均匀洗牌。</p>
     *
     * @param 候选 候选列表（通常已被洗牌袋剔除"已用"）
     * @return 抽中的灾厄；列表空返回 null
     */
    public static I灾厄事件 均匀抽(List<I灾厄事件> 候选, RandomSource random) {
        if (候选 == null || 候选.isEmpty()) return null;
        return 候选.get(random.nextInt(候选.size()));
    }

    /**
     * 清空（仅测试用）
     */
    public static void 清空() {
        注册表.clear();
    }
}
