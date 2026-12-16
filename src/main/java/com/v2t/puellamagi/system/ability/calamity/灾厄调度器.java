// 文件路径: src/main/java/com/v2t/puellamagi/system/calamity/灾厄调度器.java

package com.v2t.puellamagi.system.ability.calamity;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.calamity.I灾厄事件;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 灾厄调度器
 *
 * 两层模型的驱动核心，由服务端 tick 事件每 N tick 调用一次。
 *
 * 每次 tick 流程（对每个被标记目标）：
 * 1. 找到目标实体；找不到（卸载/下线/跨维度）→ 跳过（休眠）
 * 2. 遍历该目标的所有标记，各自按距离算强度，取最强的那条标记驱动本次发作
 * 3. 强度为 0（都太远）→ 跳过（休眠，省性能）
 * 4. 到发作间隔（间隔随强度平方衰减，越近越快）→ 从注册表抽一个灾厄执行
 *
 * 职责边界：调度器不关心标记怎么来的、不关心某灾厄具体效果、不判断"为何某标记强度大"，
 * 只负责遍历→算强度→比大小→抽取→执行。
 */
public final class 灾厄调度器 {

    private 灾厄调度器() {}

    /** 调度器 tick 周期（每多少 tick 跑一次全表）。降采样，减小开销 */
    public static final int 调度周期 = 10;

    /** 基础发作间隔（tick）。实际间隔 = 基础间隔 / 强度，强度越高越频繁 */
    private static final int 基础发作间隔 = 40;

    /**
     * 主驱动：遍历全局标记表，处理每个被标记目标
     *
     * @param server 服务器实例
     */
    public static void tick(MinecraftServer server) {
        if (server == null) return;

        Map<UUID, Map<UUID, 灾厄标记>> 标记表 = 灾厄标记管理器.获取标记表(server);
        if (标记表.isEmpty()) return;

        long gameTime = server.overworld().getGameTime();

        // 复制目标UUID列表，避免遍历中可能的并发修改
        List<UUID> 目标列表 = new ArrayList<>(标记表.keySet());

        for (UUID 目标UUID : 目标列表) {
            处理目标(server, 目标UUID, gameTime);
        }
    }

    /**
     * 处理单个被标记目标
     */
    private static void 处理目标(MinecraftServer server, UUID 目标UUID, long gameTime) {
        LivingEntity 目标 = 查找目标实体(server, 目标UUID);
        if (目标 == null) return; // 找不到目标实体 → 休眠

        // 免疫单一卡点：能完整使用灾厄能力者永远不受灾厄影响（与变身无关）。
        // 所有发作入口都在此统一前置检查，免疫规则只此一处，灾厄事件本身无需关心免疫。
        if (灾厄免疫.是否免疫(目标)) return;

        ServerLevel level = (ServerLevel) 目标.level();

        // 遍历该目标所有标记，取强度最大者
        Map<UUID, 灾厄标记> 来源表 = 灾厄标记管理器.获取目标标记(server, 目标UUID);
        if (来源表 == null || 来源表.isEmpty()) return;

        灾厄标记 最强标记 = null;
        float 最强强度 = 0f;

        for (灾厄标记 标记 : 来源表.values()) {
            // 通过锚点解析拿"这条标记此刻该按谁算距离"的锚点实体（默认=来源使用者本人，
            // 未来灾厄保护激活时=被保护者）。调度器不关心锚点是谁，只把它交给强度计算。
            Entity 锚点 = 灾厄锚点解析.解析锚点(标记, server);
            float 强度 = 灾厄强度计算.计算强度(标记, 目标, 锚点);
            if (强度 > 最强强度) {
                最强强度 = 强度;
                最强标记 = 标记;
            }
        }

        // 都太远 / 来源都不在场 → 休眠
        if (最强标记 == null || 最强强度 <= 0f) return;

        // 发作间隔：强度越高越频繁（间隔 = 基础 / 强度）
        int 间隔 = Math.max(调度周期, Math.round(基础发作间隔 / 最强强度));
        if (gameTime - 最强标记.获取上次发作时间() < 间隔) return;

        // 时停联动占位：本期暂不判时停（步骤9接入）
        boolean 时停冻结中 = false;

        // 抽取并执行灾厄（走洗牌袋：不放回抽样，当前候选池抽空才重洗，详见 灾厄洗牌袋）
        I灾厄事件 灾厄 = 灾厄洗牌袋.抽取(目标, level, 最强强度, 时停冻结中, level.getRandom());
        if (灾厄 == null) return;

        try {
            灾厄.执行(目标, level, 最强强度);
        } catch (Exception e) {
            PuellaMagi.LOGGER.error("灾厄执行出错: {}", 灾厄.获取ID(), e);
        }

        // 更新该标记的发作时间（即使未命中也算一次发作节拍）
        最强标记.设置上次发作时间(gameTime);
        灾厄标记世界数据.获取(server).标记已修改();
    }

    /**
     * 跨所有维度按 UUID 查找目标生物
     */
    private static LivingEntity 查找目标实体(MinecraftServer server, UUID 目标UUID) {
        // 优先按玩家查（最常见）
        ServerPlayer 玩家 = server.getPlayerList().getPlayer(目标UUID);
        if (玩家 != null) return 玩家;

        for (ServerLevel level : server.getAllLevels()) {
            Entity 实体 = level.getEntity(目标UUID);
            if (实体 instanceof LivingEntity 生物) {
                return 生物;
            }
        }
        return null;
    }
}
