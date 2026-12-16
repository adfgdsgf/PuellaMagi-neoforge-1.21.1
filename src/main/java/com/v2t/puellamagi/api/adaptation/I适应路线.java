package com.v2t.puellamagi.api.adaptation;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import java.util.Optional;

/** 同一现象下的一条独立适应路线。 */
public interface I适应路线 {
    ResourceLocation 获取ID();

    /** 方向为空时表示不限制方向。 */
    default boolean 符合方向(ResourceLocation 方向) { return true; }

    /** 方向等级；0表示无门槛，现象完成轮数达到该等级后才能获得。 */
    default int 方向等级() { return 0; }

    /** 旧名称兼容入口；解锁门槛统一由方向等级表达。 */
    default int 解锁所需轮数() { return 方向等级(); }

    /** 当前证据是否属于这条方向；默认沿用现象整体匹配。 */
    default boolean 匹配证据(I适应证据 证据) { return true; }

    /** 是否还能获得新成果或强化已有成果；不能用固定轮数代替收益判断。 */
    boolean 仍有可适应内容(Player 玩家, 适应快照 状态, I适应证据 证据);

    Optional<适应推进结果> 处理遭遇(Player 玩家, 适应快照 状态, I适应证据 证据);
    Optional<适应推进结果> 持续解析(Player 玩家, 适应快照 状态);
}
