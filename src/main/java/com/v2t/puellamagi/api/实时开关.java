package com.v2t.puellamagi.api;

import net.minecraft.server.level.ServerPlayer;

/** 开关运行时仍可接收按下、松开的边沿。返回 true 表示已消费重按，无需走默认关闭。 */
public interface 实时开关 extends I技能 {
    boolean 运行中重按(ServerPlayer 玩家);
    void 运行中松开(ServerPlayer 玩家);
}
