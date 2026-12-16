// 文件路径: src/main/java/com/v2t/puellamagi/system/calamity/灾厄标记管理器.java

package com.v2t.puellamagi.system.ability.calamity;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;

/**
 * 灾厄标记管理器
 *
 * 标记系统的对外门面：所有"打/查/清标记"的语义都从这里走。
 *
 * 职责边界（高内聚低耦合）：
 * - 只负责标记的增删查，封装 灾厄标记世界数据 的访问
 * - 不关心标记怎么来的（嫌疑/手动/幻象/领域都只调本类）
 * - 不关心标记之后怎么发作（发作由 灾厄调度器 驱动）
 *
 * 信息单向流动：触发方 → 本管理器 → 世界数据；调度器 → 本管理器（查询）。
 */
public final class 灾厄标记管理器 {

    private 灾厄标记管理器() {}

    // ==================== 打标记 ====================

    /**
     * 给目标打上来源使用者的灾厄标记（已存在则覆盖刷新）
     *
     * @param 目标       被标记的实体
     * @param 来源使用者 标记来源（灾厄强度按"目标→此人"距离计算）
     * @param 无视距离   true=幻象式无视距离强制发作；false=普通标记（按距离发作）
     */
    public static void 标记(LivingEntity 目标, Player 来源使用者, boolean 无视距离) {
        if (目标 == null || 来源使用者 == null) return;
        MinecraftServer server = 目标.getServer();
        if (server == null) return;

        long gameTime = 目标.level().getGameTime();
        灾厄标记 标记 = new 灾厄标记(来源使用者.getUUID(), 无视距离, gameTime);
        灾厄标记世界数据.获取(server).放入标记(目标.getUUID(), 标记);

        // 登记"曾标记者"：用于易损放大资格。即使日后取消标记，只要该目标这身易损未退完，
        // 此使用者（及其下属）打它仍享受放大；易损退到最低被移除时该名单一并清空（见 易损世界数据.移除）。
        易损世界数据.获取(server).记录曾标记者(目标.getUUID(), 来源使用者.getUUID());
    }

    // ==================== 清标记 ====================

    /**
     * 清除某目标被某来源使用者打的标记
     *
     * @return 是否确实清除了一条
     */
    public static boolean 清除(LivingEntity 目标, Player 来源使用者) {
        if (目标 == null || 来源使用者 == null) return false;
        MinecraftServer server = 目标.getServer();
        if (server == null) return false;

        boolean 移除了 = 灾厄标记世界数据.获取(server).移除标记(目标.getUUID(), 来源使用者.getUUID());
        // 该目标已无任何标记 → 联动清空洗牌进度（实现"取消标记再重上=重置"）
        if (移除了 && !是否被标记(server, 目标.getUUID())) {
            灾厄洗牌袋.清空(server, 目标.getUUID());
        }
        return 移除了;
    }

    /**
     * 清除某目标的全部标记（如目标死亡时调用）
     */
    public static boolean 清除目标全部标记(MinecraftServer server, UUID 目标UUID) {
        if (server == null || 目标UUID == null) return false;
        boolean 移除了 = 灾厄标记世界数据.获取(server).移除目标全部标记(目标UUID);
        // 标记全清 → 洗牌进度也跟着清空（无标记即无袋子）
        if (移除了) {
            灾厄洗牌袋.清空(server, 目标UUID);
        }
        return 移除了;
    }

    // ==================== 查询 ====================

    /**
     * 目标是否被任意来源标记
     */
    public static boolean 是否被标记(MinecraftServer server, UUID 目标UUID) {
        if (server == null || 目标UUID == null) return false;
        return 灾厄标记世界数据.获取(server).是否被标记(目标UUID);
    }

    /**
     * 目标是否被指定来源使用者标记
     */
    public static boolean 是否被标记(LivingEntity 目标, Player 来源使用者) {
        if (目标 == null || 来源使用者 == null) return false;
        MinecraftServer server = 目标.getServer();
        if (server == null) return false;

        Map<UUID, 灾厄标记> 来源表 = 灾厄标记世界数据.获取(server).获取目标标记(目标.getUUID());
        return 来源表 != null && 来源表.containsKey(来源使用者.getUUID());
    }

    /**
     * 获取某目标的全部标记（来源UUID → 标记），只读；无标记返回空 Map
     */
    public static Map<UUID, 灾厄标记> 获取目标标记(MinecraftServer server, UUID 目标UUID) {
        if (server == null || 目标UUID == null) return Collections.emptyMap();
        Map<UUID, 灾厄标记> 来源表 = 灾厄标记世界数据.获取(server).获取目标标记(目标UUID);
        return 来源表 == null ? Collections.emptyMap() : Collections.unmodifiableMap(来源表);
    }

    /**
     * 获取整张标记表（供调度器遍历），只读
     */
    public static Map<UUID, Map<UUID, 灾厄标记>> 获取标记表(MinecraftServer server) {
        if (server == null) return Collections.emptyMap();
        return Collections.unmodifiableMap(灾厄标记世界数据.获取(server).获取标记表());
    }
}
