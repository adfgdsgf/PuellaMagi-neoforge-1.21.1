// 文件路径: src/main/java/com/v2t/puellamagi/system/contract/契约管理器.java

package com.v2t.puellamagi.system.contract;

import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.魔法少女模组;
import com.v2t.puellamagi.api.contract.I契约;
import com.v2t.puellamagi.api.series.I系列;
import com.v2t.puellamagi.api.类型定义.魔法少女类型;
import com.v2t.puellamagi.core.config.契约配置;
import com.v2t.puellamagi.core.network.packets.s2c.契约能力同步包;
import com.v2t.puellamagi.core.network.packets.s2c.假死状态同步包;
import com.v2t.puellamagi.core.network.packets.s2c.技能能力同步包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.series.impl.灵魂宝石系列;
import com.v2t.puellamagi.system.series.系列注册表;
import com.v2t.puellamagi.system.soulgem.effect.假死状态处理器;
import com.v2t.puellamagi.system.soulgem.effect.距离效果处理器;
import com.v2t.puellamagi.system.soulgem.灵魂宝石管理器;
import com.v2t.puellamagi.system.transformation.变身管理器;
import com.v2t.puellamagi.system.transformation.魔法少女类型注册表;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/**
 * 契约管理器
 *
 * 职责：
 * - 签订/解除契约的统一入口
 * - 冷却检查
 * - 状态同步
 */
public final class 契约管理器 {
    private 契约管理器() {}

    //==================== 契约查询 ====================

    public static Optional<I契约> 获取契约(Player player) {
        return 获取契约能力(player).map(cap -> cap);
    }

    public static Optional<契约能力> 获取契约能力(Player player) {
        if (player == null) return Optional.empty();
        return Optional.of(player.getData(模组附件.契约能力));
    }

    public static boolean 是否已契约(Player player) {
        return 获取契约(player)
                .map(I契约::是否已契约)
                .orElse(false);
    }

    public static boolean 属于系列(Player player, ResourceLocation id) {
        return 获取契约(player).filter(I契约::是否已契约).map(I契约::获取系列ID).filter(id::equals).isPresent();
    }

    public static Optional<I系列> 获取所属系列(Player player) {
        return 获取契约(player).filter(I契约::是否已契约)
                .map(I契约::获取系列ID)
                .flatMap(系列注册表::获取);
    }

    public static Optional<ResourceLocation> 固有能力ID(Player player) {
        return 获取所属系列(player).filter(系列 -> 系列.已解放固有能力(player))
                .flatMap(系列 -> 获取类型(player)).map(魔法少女类型::获取固有能力ID);
    }

    public static Optional<魔法少女类型> 获取类型(Player player) {
        return 获取契约(player).filter(I契约::是否已契约)
                .map(I契约::获取类型ID)
                .flatMap(魔法少女类型注册表::获取);
    }

    // ==================== 冷却查询 ====================

    /**
     * 检查玩家是否在重签冷却中
     */
    public static boolean 是否冷却中(ServerPlayer player) {
        if (!契约配置.是否启用重签冷却()) {
            return false;
        }
        if (契约配置.创造模式绕过冷却() && player.isCreative()) {
            return false;
        }

        long gameTime = player.level().getGameTime();
        return 获取契约能力(player)
                .map(cap -> cap.是否冷却中(gameTime))
                .orElse(false);
    }

    /**
     * 获取剩余冷却显示值
     *游戏时间模式返回天数，现实时间模式返回分钟数
     */
    public static int 获取剩余冷却显示值(ServerPlayer player) {
        long gameTime = player.level().getGameTime();
        return 获取契约能力(player)
                .map(cap -> cap.获取剩余冷却显示值(gameTime))
                .orElse(0);
    }

    // ==================== 契约操作 ====================

    /**
     * 签订契约
     *
     * @return 是否成功
     */
    public static boolean 签订契约(ServerPlayer player, ResourceLocation seriesId, ResourceLocation typeId) {
        // 检查冷却
        if (是否冷却中(player)) {
            int value = 获取剩余冷却显示值(player);
            String messageKey = 契约配置.是游戏时间模式()
                    ? "message.puellamagi.contract.cooldown.game_time"
                    : "message.puellamagi.contract.cooldown.real_time";
            player.displayClientMessage(
                    Component.translatable(messageKey, value)
                            .withStyle(ChatFormatting.RED),
                    false
            );
            魔法少女模组.LOGGER.info("玩家 {} 签订契约失败：冷却中",
                    player.getName().getString());
            return false;
        }

        Optional<I系列> seriesOpt = 系列注册表.获取(seriesId);
        if (seriesOpt.isEmpty()) {
            魔法少女模组.LOGGER.warn("签订契约失败：系列 {} 不存在", seriesId);
            return false;
        }

        Optional<魔法少女类型> typeOpt = 魔法少女类型注册表.获取(typeId);
        if (typeOpt.isEmpty()) {
            魔法少女模组.LOGGER.warn("签订契约失败：类型 {} 不存在", typeId);
            return false;
        }
        魔法少女类型 type = typeOpt.get();
        if (!type.获取所属系列().equals(seriesId)) {
            魔法少女模组.LOGGER.warn("签订契约失败：类型 {} 不属于系列 {}", typeId, seriesId);
            return false;
        }

        Optional<I契约> contractOpt = 获取契约(player);
        if (contractOpt.isEmpty()) {
            魔法少女模组.LOGGER.error("签订契约失败：玩家 {} 没有契约能力", player.getName().getString());
            return false;
        }

        I契约 contract = contractOpt.get();

        if (contract.是否已契约()) {
            魔法少女模组.LOGGER.info("玩家 {} 已有契约，将被覆盖", player.getName().getString());
            解除契约内部(player, false, false);  // 覆盖时不设置冷却
        }

        long gameTime = player.level().getGameTime();
        contract.签订契约(seriesId, typeId, gameTime);

        玩家能力.获取变身能力(player).ifPresent(cap -> {
            cap.设置所属系列(seriesId);
            cap.设置少女类型(typeId);
        });

        I系列 series = seriesOpt.get();
        series.加入系列时(player);

        魔法少女模组.LOGGER.info("玩家 {} 签订契约：系列={}, 类型={}",
                player.getName().getString(), seriesId, typeId);

        // 同步契约状态和技能状态到客户端
        同步契约状态(player);
        变身管理器.同步变身数据(player);
        同步技能状态(player);

        // 如果是灵魂宝石系，自动发放灵魂宝石
        if (灵魂宝石系列.ID.equals(seriesId)) {
            灵魂宝石管理器.尝试发放灵魂宝石(player);
        }

        return true;
    }

    /**
     * 解除契约（正常解除，设置冷却）
     */
    public static boolean 解除契约(ServerPlayer player) {
        return 解除契约内部(player, true, true);
    }

    /**
     * 因死亡解除契约（灵魂宝石销毁等）
     * 设置冷却，但不需要同步（玩家马上死亡）
     */
    public static boolean 因死亡解除契约(ServerPlayer player) {
        return 解除契约内部(player, false, true);
    }

    /**
     * 内部解除契约
     *
     * @param player 玩家
     * @param sendSync 是否同步到客户端
     * @param setCooldown 是否设置冷却
     */
    private static boolean 解除契约内部(ServerPlayer player, boolean sendSync, boolean setCooldown) {
        Optional<契约能力> contractOpt = 获取契约能力(player);
        if (contractOpt.isEmpty() || !contractOpt.get().是否已契约()) {
            return false;
        }

        契约能力 contract = contractOpt.get();
        ResourceLocation seriesId = contract.获取系列ID();

        // 强制退出假死
        if (假死状态处理器.是否假死中(player)) {
            假死状态处理器.强制退出(player);
        }

        // 清除假死相关状态
        假死状态处理器.清除玩家状态(player.getUUID());

        // 清除距离效果状态
        距离效果处理器.onPlayerLogout(player.getUUID());

        // 解除变身
        玩家能力.获取变身能力(player).ifPresent(cap -> {
            if (cap.是否已变身()) {
                变身管理器.解除变身(player);
            }
            cap.清空();
        });

        // 重置技能
        玩家能力.获取技能能力(player).ifPresent(skillCap -> {
            skillCap.重置所有预设();
            skillCap.清除所有冷却();
        });

        // 调用系列离开回调
        if (seriesId != null) {
            系列注册表.获取(seriesId).ifPresent(series -> series.离开系列时(player));
        }

        // 解除契约数据
        contract.解除契约();
        // 离开系列后，保留的通用资源不再享受原系列的容量倍率。
        资源管理器.获取资源池完整(player).ifPresent(池 -> {
            for (var 资源 : java.util.List.copyOf(池.获取全部资源ID()))
                资源管理器.确保资源就绪(player, 资源);
        });
        资源管理器.同步(player);

        // 设置重签冷却
        if (setCooldown && 契约配置.是否启用重签冷却()) {
            long gameTime = player.level().getGameTime();
            contract.设置重签冷却(gameTime);
            魔法少女模组.LOGGER.info("玩家 {} 设置重签冷却", player.getName().getString());
        }

        魔法少女模组.LOGGER.info("玩家 {} 解除契约", player.getName().getString());

        // 同步状态到客户端
        if (sendSync) {
            同步契约状态(player);
            变身管理器.同步变身数据(player);
            同步技能状态(player);
            // 确保客户端清除假死状态
            网络工具.发送给玩家(player, new 假死状态同步包(false));
        }

        return true;
    }

    // ==================== 同步方法 ====================

    public static void 同步契约状态(ServerPlayer player) {
        获取契约能力(player).ifPresent(contract -> {
            契约能力同步包 packet = new 契约能力同步包(contract.写入NBT());
            网络工具.发送给玩家(player, packet);
        });
    }

    private static void 同步技能状态(ServerPlayer player) {
        玩家能力.获取技能能力(player).ifPresent(skillCap -> {
            技能能力同步包 packet = new 技能能力同步包(player.getUUID(), skillCap.写入NBT());
            网络工具.发送给玩家(player, packet);
        });
    }

    // ==================== 变身检查 ====================

    public static boolean 可以变身(Player player) {
        return 是否已契约(player);
    }
}
