// 文件路径: src/main/java/com/v2t/puellamagi/system/transformation/变身管理器.java

package com.v2t.puellamagi.system.transformation;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.api.series.变身供能;
import com.v2t.puellamagi.魔法少女模组;
import com.v2t.puellamagi.core.config.契约配置;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.api.类型定义.魔法少女类型;
import com.v2t.puellamagi.core.network.packets.s2c.变身同步包;
import com.v2t.puellamagi.system.ability.能力管理器;
import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 变身系统的统一入口
 * 所有变身/解除变身操作都通过此类进行
 *
 * 变身流程：
 * 1. 检查契约状态
 * 2. 从类型注册表查询类型定义
 * 3. 清除旧能力（如果有）
 * 4. 激活新能力
 */
public final class 变身管理器 {
    private 变身管理器() {}

    public static long 剩余冷却(ServerPlayer player) {
        return player.isCreative() ? 0 : player.getData(模组附件.变身能力).剩余冷却(player.level().getGameTime());
    }

    /** 按键请求保持幂等，客户端状态过期时只向本人回传实际状态。 */
    public static String 处理变身意图(ServerPlayer player, boolean transform) {
        return 处理变身意图(player, transform, 变身演出.无);
    }

    public static String 处理变身意图(ServerPlayer player, boolean transform, 变身演出 style) {
        if (玩家能力.是否已变身(player) == transform) {
            玩家能力.获取变身能力(player).ifPresent(cap -> 网络工具.发送给玩家(player,
                    new 变身同步包(player.getUUID(), cap.写入NBT())));
            return transform ? "message.puellamagi.transform_fail_already" : "message.puellamagi.detransform";
        }
        if (!transform) {
            解除变身(player);
            return "message.puellamagi.detransform";
        }
        if (剩余冷却(player) > 0) return "message.puellamagi.transform_fail_cooldown";
        if (!契约管理器.是否已契约(player)) return "message.puellamagi.transform_fail_no_contract";
        var type = 契约管理器.获取类型(player).orElse(null);
        if (type == null) return "message.puellamagi.transform_fail_unknown_type";
        return 尝试变身(player, type.获取ID(), style) ? "message.puellamagi.transform_success" : type.变身条件提示键();
    }

    /**
     * 尝试变身
     * @param player 玩家（必须是ServerPlayer）
     * @param girlTypeId 魔法少女类型ID
     * @return 是否成功
     */
    public static boolean 尝试变身(Player player, ResourceLocation girlTypeId) {
        return 尝试变身(player, girlTypeId, 变身演出.无);
    }

    private static boolean 尝试变身(Player player, ResourceLocation girlTypeId, 变身演出 style) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            魔法少女模组.LOGGER.warn("尝试在客户端调用变身，已忽略");
            return false;
        }

        if (剩余冷却(serverPlayer) > 0) return false;
        // ===== 检查契约 =====
        if (!契约管理器.可以变身(serverPlayer)) {
            魔法少女模组.LOGGER.debug("玩家 {} 未签订契约，无法变身", serverPlayer.getName().getString());
            return false;
        }

        if (契约管理器.获取所属系列(player).filter(s -> !s.供能状态(serverPlayer).能维持()).isPresent()) return false;

        // ===== 验证类型与契约匹配 =====
        var contractTypeOpt = 契约管理器.获取类型(serverPlayer);
        if (contractTypeOpt.isEmpty() || !contractTypeOpt.get().获取ID().equals(girlTypeId)) {
            魔法少女模组.LOGGER.warn("玩家 {} 请求变身类型 {} 与契约不匹配",serverPlayer.getName().getString(), girlTypeId);
            return false;
        }

        // ===== 查询类型定义 =====
        魔法少女类型 type = 魔法少女类型注册表.获取(girlTypeId).orElse(null);
        if (type == null) {
            魔法少女模组.LOGGER.warn("未知的魔法少女类型: {}", girlTypeId);
            return false;
        }

        if (!type.满足变身条件(serverPlayer)) {
            魔法少女模组.LOGGER.debug("玩家 {} 未满足类型 {} 的变身物品条件",
                    serverPlayer.getName().getString(), girlTypeId);
            return false;
        }

        return 玩家能力.获取变身能力(serverPlayer).map(cap -> {
            //检查：已经变身
            if (cap.是否已变身()) {
                return false;
            }


            // ===== 清除旧能力（确保干净状态）=====
            能力管理器.失效能力(serverPlayer);

            // 执行变身
            cap.设置变身状态(true);
            cap.设置少女类型(girlTypeId);
            cap.设置所属系列(type.获取所属系列());

            boolean selected = style.可用();
            cap.设置模型(selected ? style.model() : type.获取默认模型());
            if (selected && !变身演出.跳过(serverPlayer)) {
                cap.开始演出(style.motion(), serverPlayer.level().getGameTime());
                变身保护.更新(serverPlayer);
            }

            // 激活对应的能力
            ResourceLocation abilityId = type.获取固有能力ID();
            激活能力(serverPlayer, abilityId);
            契约管理器.获取所属系列(player).ifPresent(series -> series.变身时(player));

            // 同步给客户端
            com.v2t.puellamagi.system.adaptation.适应管理器.变身状态变化(serverPlayer);
            同步变身数据(serverPlayer);

            魔法少女模组.LOGGER.debug("玩家 {} 变身为 {}，能力:{}",
                    serverPlayer.getName().getString(), girlTypeId, abilityId);

            return true;
        }).orElse(false);
    }

    /**
     * 解除变身
     * @param player 玩家（必须是ServerPlayer）
     * @return 是否成功
     */
    public static boolean 解除变身(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            魔法少女模组.LOGGER.warn("尝试在客户端调用解除变身，已忽略");
            return false;
        }

        return 玩家能力.获取变身能力(serverPlayer).map(cap -> {
            // 检查：未变身
            if (!cap.是否已变身()) {
                return false;
            }

            // 先读取维持条件。清理技能和还原身体都会改变资源与形态状态。
            var series = 契约管理器.获取所属系列(serverPlayer);
            var supply = series.map(s -> s.供能状态(serverPlayer)).orElse(变身供能.充足);
            int cooldown = supply.再变身秒数(契约配置.再变身冷却秒.get(),
                    契约配置.耗尽再变身冷却秒.get(), 契约配置.临界余量百分比.get());

            com.v2t.puellamagi.system.skill.技能管理器.解除变身(serverPlayer);
            com.v2t.puellamagi.system.resource.出力管理器.清理(serverPlayer);
            // 先失效能力（清理时停、丝线等效果）
            能力管理器.失效能力(serverPlayer);

            // 力场护盾是"变身期间的临时战斗状态"：解除变身即消失。
            // 不清的话护盾会在解除变身后继续拦伤害（状态按 UUID 存于内存表，与能力实例无关）。
            com.v2t.puellamagi.system.ability.barrier.护盾管理器.清理玩家(serverPlayer.getUUID());
            com.v2t.puellamagi.system.ability.barrier.护盾同步器.同步(serverPlayer);

            // 执行解除
            series.ifPresent(s -> s.解除变身时(serverPlayer));
            cap.解除(serverPlayer.level().getGameTime(), serverPlayer.isCreative() ? 0 : cooldown);
            变身保护.更新(serverPlayer);

            // 同步给客户端
            com.v2t.puellamagi.system.adaptation.适应管理器.变身状态变化(serverPlayer);
            同步变身数据(serverPlayer);

            魔法少女模组.LOGGER.debug("玩家 {} 解除变身", serverPlayer.getName().getString());

            return true;
        }).orElse(false);
    }

    /**
     * 切换变身状态（变身↔解除）
     */
    public static void 切换变身(Player player) {
        if (玩家能力.是否已变身(player)) {
            解除变身(player);
        } else {
            // 从契约获取类型
            契约管理器.获取类型(player).ifPresent(type -> {
                尝试变身(player, type.获取ID());
            });
        }
    }

    /**
     * 强制解除变身（用于死亡、特殊情况）
     */
    public static void 强制解除变身(Player player) {
        解除变身(player);
    }

    /**
     * 激活玩家的能力
     */
    private static void 激活能力(ServerPlayer player, ResourceLocation abilityId) {
        boolean success = 能力管理器.激活能力(player, abilityId);
        if (!success) {
            魔法少女模组.LOGGER.warn("玩家 {} 激活能力失败: {}", player.getName().getString(), abilityId);
        }
    }

    /**
     * 同步变身数据给客户端
     */
    public static void 同步变身数据(ServerPlayer player) {
        玩家能力.获取变身能力(player).ifPresent(cap -> {
            变身同步包 packet = new 变身同步包(player.getUUID(), cap.写入NBT());
            // 发送给自己
            网络工具.发送给玩家(player, packet);
            // 发送给附近能看到的玩家
            网络工具.发送给追踪者(player, packet);
        });
    }
}
