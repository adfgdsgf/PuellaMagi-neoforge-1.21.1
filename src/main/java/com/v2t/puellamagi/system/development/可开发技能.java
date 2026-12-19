package com.v2t.puellamagi.system.development;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.foundation.operation.运用会话;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Map;

/** 技能定义可共享，运行状态按玩家与技能隔离。投入由每次运用的最终状态结算。 */
public interface 可开发技能 extends I技能 {
    运用会话<ServerPlayer, ?> 创建会话();
    /** 本体未进入观察者的实体追踪范围时，技能只发布自己拥有的世界结构。 */
    default com.v2t.puellamagi.core.network.packets.s2c.造物显现包 远处显现(ServerPlayer 来源, java.util.UUID 编号) {
        return com.v2t.puellamagi.core.network.packets.s2c.造物显现包.撤下(来源.level().dimension().location(),编号);
    }

    default void 操作反馈(ServerPlayer p, net.minecraft.network.chat.Component message) {
        p.displayClientMessage(message,true);
    }

    @Override default 按键类型 获取按键类型() { return 按键类型.切换; }
    @Override default int 获取冷却时间() { return 0; }
    @Override default 消耗时机 获取消耗时机() { return 消耗时机.无; }
    default Map<技能交互, 技巧> 交互表() { return Map.of(); }
    default boolean 接收交互(Player player, 技能交互 input) { return 交互表().containsKey(input); }
    /** 共享组合键可让位给另一项已开启技能的主要操作。 */
    default boolean 备用交互(技能交互 input) { return false; }
    @Override default boolean 回放重演时跳过执行() { return true; }
    @Override default boolean 可以使用(Player player) { return !player.isSleeping(); }

    @Override default boolean 是否开启(Player player) {
        return player instanceof ServerPlayer p && 运用入口.使用中(p, this);
    }

    @Override default void 执行(Player player, Level level) {
        if (player instanceof ServerPlayer p) 运用入口.按下(p, this);
    }

    @Override default boolean 槽位可关闭() { return !交互表().containsKey(技能交互.槽位点按); }

    @Override default boolean 请求关闭(Player player, Level level, com.v2t.puellamagi.api.技能关闭原因 reason) {
        if (reason != com.v2t.puellamagi.api.技能关闭原因.玩家主动 || !(player instanceof ServerPlayer p))
            return I技能.super.请求关闭(player,level,reason);
        if (!允许关闭(reason)) return false;
        var error = 运用入口.会话(p,this).停操(p);
        error.ifPresent(msg -> 操作反馈(p,msg));
        return error.isEmpty();
    }

    @Override default void 关闭时(Player player, Level level) {
        if (player instanceof ServerPlayer p) 运用入口.结束(p, this);
    }

    @Override default void 开启tick(Player player, Level level) {
        if (!(player instanceof ServerPlayer p)) return;
        if (p.isAlive() && !p.isSpectator() && !p.isRemoved() && 玩家能力.是否已变身(p)) {
            运用入口.会话(p, this).tick(p);
        } else 运用入口.交存(p);
    }
}
