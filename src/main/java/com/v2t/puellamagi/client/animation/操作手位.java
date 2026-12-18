package com.v2t.puellamagi.client.animation;

import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

/** 有一只空手时优先使用空手，两侧同状态时使用惯用手。 */
public final class 操作手位 {
    private 操作手位() {}

    public static HumanoidArm 优先空手(Player p) {
        return 优先空手(p.getMainArm(), p.getMainHandItem().isEmpty(), p.getOffhandItem().isEmpty());
    }

    public static HumanoidArm 优先空手(HumanoidArm main, boolean mainEmpty, boolean offEmpty) {
        return !mainEmpty && offEmpty ? main.getOpposite() : main;
    }
}
