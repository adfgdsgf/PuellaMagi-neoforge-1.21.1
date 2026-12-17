// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/灾厄标记同步器.java

package com.v2t.puellamagi.system.ability.calamity;

import com.v2t.puellamagi.core.network.packets.s2c.灾厄标记同步包;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 灾厄标记同步器（服务端 → 客户端的标记 HUD 数据下发）
 *
 * <h2>职责</h2>
 * 每个驱动周期把"<b>每个来源使用者</b> 各自标记了哪些目标（含目标位置/强度/易损）"组装成包，
 * 只发给该来源使用者本人。标记是私人视角，故按来源使用者聚合、点对点下发，不广播。
 *
 * <h2>为何按来源使用者聚合</h2>
 * 标记表底层是"目标 → {来源 → 标记}"（一个目标可被多人标记）。HUD 是"我看我标记的谁"，
 * 需要的是"来源 → 目标列表"的反向视图。本同步器做这层反转，并就地算好强度/易损/位置。
 *
 * <h2>数值来源单一</h2>
 * 强度走 {@link 灾厄锚点解析}+{@link 灾厄强度计算}（与调度器/伤害同一套），易损读 {@link 易损管理器}，
 * 服务端算好直接发，客户端零公式复刻。
 *
 * <p>由灾厄服务端 tick（与调度器/易损同周期）驱动，见 {@code 灾厄事件}。</p>
 */
public final class 灾厄标记同步器 {

    private 灾厄标记同步器() {}

    /**
     * 驱动一次全量标记同步：按来源使用者聚合并下发给各自本人
     */
    public static void 驱动(MinecraftServer server) {
        if (server == null) return;

        Map<UUID, Map<UUID, 灾厄标记>> 标记表 = 灾厄标记管理器.获取标记表(server);
        if (标记表.isEmpty()) {
            // 无任何标记：给"刚清空标记"的玩家也要发空包，否则客户端残留旧HUD。
            // 但全员发空包浪费，故这里依赖"曾有标记的玩家"——简单起见：标记表空时不主动发，
            // 由"取消标记/目标消失"时下一周期该来源若仍在标记表则收到更新；
            // 已无标记的来源最后一次会收到不含其目标的包（见下：仍会遍历到曾经的来源）。
            // 为确保清空及时，这里改为：遍历在线玩家中"上一周期有发过"的，发空包。
            清空所有在线玩家(server);
            return;
        }

        // 反转聚合：来源使用者UUID → 该来源标记的目标条目列表
        Map<UUID, List<灾厄标记同步包.条目>> 按来源 = new HashMap<>();

        for (Map.Entry<UUID, Map<UUID, 灾厄标记>> 目标项 : 标记表.entrySet()) {
            UUID 目标UUID = 目标项.getKey();
            LivingEntity 目标 = 查找目标实体(server, 目标UUID);
            if (目标 == null) continue; // 目标不在场 → 本周期不显示（与调度器休眠一致）

            ServerLevel 目标维度 = (ServerLevel) 目标.level();
            float 易损 = 易损管理器.获取易损倍率(server, 目标UUID);

            for (灾厄标记 标记 : 目标项.getValue().values()) {
                UUID 来源UUID = 标记.获取来源使用者UUID();

                // 该标记此刻的强度（按锚点距离；锚点解析保护时会重定向）
                Entity 锚点 = 灾厄锚点解析.解析锚点(标记, server);
                float 强度 = 灾厄强度计算.计算强度(标记, 目标, 锚点);

                按来源.computeIfAbsent(来源UUID, k -> new ArrayList<>())
                        .add(new 灾厄标记同步包.条目(
                                目标UUID,
                                目标.getX(),
                                目标.getEyeY(),
                                目标.getZ(),
                                目标维度.dimension().location(),
                                强度,
                                易损
                        ));
            }
        }

        // 给每个在线来源使用者发其专属标记列表；曾有标记但本周期无的，发空包清屏
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            List<灾厄标记同步包.条目> 列表 = 按来源.getOrDefault(player.getUUID(), List.of());
            网络工具.发送给玩家(player, new 灾厄标记同步包(new ArrayList<>(列表)));
        }
    }

    /**
     * 标记表为空时，给所有在线玩家发空包，确保客户端 HUD 及时清空
     */
    private static void 清空所有在线玩家(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            网络工具.发送给玩家(player, new 灾厄标记同步包(new ArrayList<>()));
        }
    }

    /**
     * 跨维度按 UUID 查找目标生物（与调度器/易损同款查找）
     */
    private static LivingEntity 查找目标实体(MinecraftServer server, UUID 目标UUID) {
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
