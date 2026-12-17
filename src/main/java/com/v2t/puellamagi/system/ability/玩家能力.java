package com.v2t.puellamagi.system.ability;

import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.resource.资源池能力;
import com.v2t.puellamagi.system.skill.技能能力;
import com.v2t.puellamagi.system.transformation.变身能力;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/** 双端共用的玩家附件访问。契约、系列归属、资源数值及生存规则由各自的模块提供。 */
public final class 玩家能力 {
    private 玩家能力() {}

    public static boolean 应该跳过限制(Player player) {
        return player != null && player.isCreative();
    }

    public static Optional<变身能力> 获取变身能力(Player player) {
        return Optional.ofNullable(player).map(p -> p.getData(ModCapabilities.变身能力));
    }

    public static boolean 是否已变身(Player player) {
        return 获取变身能力(player).map(变身能力::是否已变身).orElse(false);
    }

    public static Optional<资源池能力> 获取资源池(Player player) {
        return Optional.ofNullable(player).map(p -> p.getData(ModCapabilities.资源池能力));
    }

    public static Optional<技能能力> 获取技能能力(Player player) {
        return Optional.ofNullable(player).map(p -> p.getData(ModCapabilities.技能能力));
    }

    public static boolean 技能是否冷却中(Player player, ResourceLocation skillId) {
        return 获取技能能力(player).map(cap -> cap.是否冷却中(skillId)).orElse(false);
    }
}
