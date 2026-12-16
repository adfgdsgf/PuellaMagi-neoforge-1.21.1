// 文件路径: src/main/java/com/v2t/puellamagi/util/能力工具.java

package com.v2t.puellamagi.util;

import com.v2t.puellamagi.api.I可变身;
import com.v2t.puellamagi.api.contract.I契约;
import com.v2t.puellamagi.core.network.packets.s2c.契约能力同步包;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.contract.契约能力;
import com.v2t.puellamagi.system.resource.impl.污浊度资源;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.series.impl.灵魂宝石系列;
import com.v2t.puellamagi.system.skill.技能能力;
import com.v2t.puellamagi.system.soulgem.effect.假死状态处理器;
import com.v2t.puellamagi.system.transformation.变身能力;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/**
 * Capability获取工具
 * 统一封装获取逻辑，避免到处写getCapability
 */
public final class 能力工具 {
    private 能力工具() {}

    //==================== 通用后门 ====================

    /**
     * 检查玩家是否应该跳过各种限制（创造模式后门）
     * 统一入口，避免到处写 isCreative()
     *
     * 跳过的限制包括：
     * - 技能CD
     * - 污浊度消耗
     * - 蓄力时间（瞬发）
     * - 其他资源消耗
     */
    public static boolean 应该跳过限制(Player player) {
        return player != null && player.isCreative();
    }

    // ==================== 变身能力 ====================

    /**
     * 获取玩家的变身能力
     */
    public static Optional<I可变身> 获取变身能力(Player player) {
        if (player == null) return Optional.empty();
        return Optional.of(player.getData(ModCapabilities.变身能力));
    }

    /**
     * 获取变身能力（完整类型，用于需要额外方法时）
     */
    public static Optional<变身能力> 获取变身能力完整(Player player) {
        Optional<I可变身> opt = 获取变身能力(player);
        if (opt.isPresent() && opt.get() instanceof 变身能力 full) {
            return Optional.of(full);
        }
        return Optional.empty();
    }

    /**
     * 便捷方法：判断玩家是否已变身
     */
    public static boolean 是否已变身(Player player) {
        return 获取变身能力(player).map(I可变身::是否已变身)
                .orElse(false);
    }

    // ==================== 资源池能力 ====================

    /**
     * 获取玩家的资源池能力（接口类型）。
     *
     * <p>资源池是"一个 Capability 装 N 种资源"的通用池（魔力值/未来的体力、灵力等），
     * 与污浊度那种"一种资源一个 Capability"的旧路子不同——故这里只有一个入口，
     * 具体要哪种资源由调用方传资源ID给 {@code 资源管理器}。</p>
     */
    public static Optional<com.v2t.puellamagi.api.resource.I资源池> 获取资源池(Player player) {
        if (player == null) return Optional.empty();
        return Optional.of(player.getData(ModCapabilities.资源池能力));
    }

    /**
     * 获取资源池能力（完整类型，用于需要 复制自/重生重置 等额外方法时）。
     */
    public static Optional<com.v2t.puellamagi.system.resource.资源池能力> 获取资源池完整(Player player) {
        Optional<com.v2t.puellamagi.api.resource.I资源池> opt = 获取资源池(player);
        if (opt.isPresent()
                && opt.get() instanceof com.v2t.puellamagi.system.resource.资源池能力 full) {
            return Optional.of(full);
        }
        return Optional.empty();
    }

    // ==================== 技能能力 ====================

    /**
     * 获取玩家的技能能力
     */
    public static Optional<技能能力> 获取技能能力(Player player) {
        if (player == null) return Optional.empty();
        return Optional.of(player.getData(ModCapabilities.技能能力));
    }

    /**
     * 便捷方法：检查技能是否在冷却中
     */
    public static boolean 技能是否冷却中(Player player, ResourceLocation skillId) {
        return 获取技能能力(player)
                .map(cap -> cap.是否冷却中(skillId))
                .orElse(false);
    }

    /**
     * 便捷方法：获取技能剩余冷却
     */
    public static int 获取技能剩余冷却(Player player, ResourceLocation skillId) {
        return 获取技能能力(player)
                .map(cap -> cap.获取剩余冷却(skillId))
                .orElse(0);
    }

    // ==================== 契约能力 ====================

    /**
     * 获取玩家的契约能力（接口类型）
     */
    public static Optional<I契约> 获取契约能力(Player player) {
        if (player == null) return Optional.empty();
        return Optional.of(player.getData(ModCapabilities.契约能力));
    }

    /**
     * 获取契约能力（完整类型）
     */
    public static Optional<契约能力> 获取契约能力完整(Player player) {
        Optional<I契约> opt = 获取契约能力(player);
        if (opt.isPresent() && opt.get() instanceof 契约能力 full) {
            return Optional.of(full);
        }
        return Optional.empty();
    }

    /**
     * 便捷方法：判断玩家是否已契约
     */
    public static boolean 是否已契约(Player player) {
        return 获取契约能力(player)
                .map(I契约::是否已契约)
                .orElse(false);
    }

    /**
     * 便捷方法：判断玩家是否为灵魂宝石系
     */
    public static boolean 是灵魂宝石系(Player player) {
        return 获取契约能力(player)
                .map(contract -> {
                    ResourceLocation seriesId = contract.获取系列ID();
                    return 灵魂宝石系列.ID.equals(seriesId);
                })
                .orElse(false);
    }

    /**
     * 同步契约能力到客户端
     */
    public static void 同步契约能力(ServerPlayer player) {
        if (player == null) return;
        获取契约能力完整(player).ifPresent(cap -> {
            契约能力同步包 packet = new 契约能力同步包(cap.写入NBT());
            网络工具.发送给玩家(player, packet);
        });
    }

    // ==================== 污浊度（已下沉到通用资源体系）====================

    /**
     * 便捷方法：获取污浊度百分比 0~1。
     *
     * <h3>为什么这两个方法留在这里而不是删掉</h3>
     * 污浊度的<b>存储</b>已下沉到通用资源池（见 {@code 污浊度资源}），故这里不再有
     * "污浊度能力"可取。但"污浊度百分比"与"是否已满"被<b>双端</b>共同需要
     * （服务端判魔女化、客户端画 HUD），且都只是对资源层的一次读取 + 一个固定资源ID。
     *
     * <p>保留这层的唯一理由是<b>屏蔽资源ID</b>：否则每个调用点都要自己 import
     * {@code 污浊度资源} 并记得传 {@code 污浊度资源.ID}，一旦哪天污浊度的资源ID变了
     * 就要改一片。这与"纯改名转发"不同——它消除的是重复的常量引用，不是重复的语义。</p>
     *
     * <p>注意：这两个方法在客户端与服务端都能调，因为资源池是 Capability，
     * 客户端那份由 {@code 资源同步包} 保持最新。</p>
     */
    public static float 获取污浊度百分比(Player player) {
        return 资源管理器.获取百分比(player, 污浊度资源.ID);
    }

    /**
     * 便捷方法：污浊度是否已满（魔女化边缘）。
     *
     * <p>污浊度是<b>逆向</b>资源，"满"意味着抵达上限即最糟状态，
     * 故这里查的是资源层的"耗尽"（逆向资源的耗尽 = 数值触顶）。</p>
     */
    public static boolean 污浊度是否已满(Player player) {
        return 资源管理器.是否耗尽(player, 污浊度资源.ID);
    }

    // ==================== 假死状态 ====================

    /**
     * 便捷方法：判断玩家是否处于假死状态
     */
    public static boolean 是否假死中(Player player) {
        return 假死状态处理器.是否假死中(player);
    }

    /**
     * 便捷方法：判断玩家是否处于空血假死状态
     */
    public static boolean 是否空血假死(Player player) {
        return 假死状态处理器.是否空血假死(player);
    }

    /**
     * 检查实体是否为空血假死的玩家（供Mixin使用）
     *
     * @param entity 任意实体
     * @return 如果是空血假死的玩家返回true
     */
    public static boolean 是空血假死玩家(net.minecraft.world.entity.Entity entity) {
        if (!(entity instanceof Player player)) return false;
        return 假死状态处理器.是否空血假死(player);
    }

    // ==================== 致命伤害判断 ====================

    /**
     * 判断是否为致命伤害（应该绕过假死系统，直接死亡）
     *
     * 包括：
     * - /kill 命令（GENERIC_KILL）
     * - 虚空伤害（FELL_OUT_OF_WORLD）
     * - 其他绕过无敌的伤害（BYPASSES_INVULNERABILITY标签）
     *
     * @param source 伤害来源
     * @return 是否为致命伤害
     */
    public static boolean 是致命伤害(DamageSource source) {
        if (source == null) return false;
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }
}
