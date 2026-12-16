package com.v2t.puellamagi.api.类型定义;

import net.minecraft.world.entity.player.Player;

@FunctionalInterface
public interface I变身条件 {
    boolean 满足(Player 玩家);

    default String 失败提示键() {
        return "message.puellamagi.transform_fail_condition";
    }

    static I变身条件 无条件() {
        return 玩家 -> true;
    }
}
