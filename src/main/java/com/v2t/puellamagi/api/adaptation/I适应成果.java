package com.v2t.puellamagi.api.adaptation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import java.util.Optional;

/** 适应成果的独立行为契约；成果同时定义一个适应方向。 */
public interface I适应成果 {
    ResourceLocation 获取ID();

    /** 渐进成果从首轮开始产生可调出力，布尔成果满轮才生效。 */
    default boolean 逐轮增强() { return false; }


    /** 转动等级达到该等级时可以获得此方向。 */
    default int 方向等级() { return 0; }

    /** 额外条件满足后才允许获得此方向。 */
    default boolean 满足额外解锁条件(Player 玩家, 适应快照 状态) { return true; }

    /** 额外解锁判定可读取的全局瞬时事实。 */
    default boolean 满足额外解锁条件(Player 玩家, 适应快照 状态, 适应事实快照 事实) {
        return 满足额外解锁条件(玩家, 状态);
    }

    /** 获取成果当前进度；默认成果获得即视为完成。 */
    default double 获取进度(适应快照 状态) {
        return 状态.已获得成果().contains(获取ID()) ? 1.0D : 0.0D;
    }

    /** 数值从所属现象快照计算；非数值成果不参与聚合。 */
    default Optional<适应数值贡献> 获取数值贡献(Player 玩家, 适应快照 状态) {
        return Optional.empty();
    }

    /** 对转动开始前已经获得的方向执行一次强化。 */
    default void 强化(Player 玩家, 适应快照 状态, CompoundTag 成果状态) {}

    void 应用(Player 玩家, 适应快照 状态);
    void 移除(Player 玩家, 适应快照 状态);

    /** 已有成果强化后刷新效果；不能当成再次获取并重复叠加。 */
    default void 更新(Player 玩家, 适应快照 旧状态, 适应快照 新状态) {}
    default boolean 结果有效(Player 玩家, 适应结算上下文 上下文, 适应快照 状态) { return true; }
}
