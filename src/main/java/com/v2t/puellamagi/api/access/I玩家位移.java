package com.v2t.puellamagi.api.access;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** 服务端本次移动实际接受的位移。与服务器暂存的受力速度分开。 */
public interface I玩家位移 {
    Vec3 puellamagi$recentMotion();

    static Vec3 读取(ServerPlayer 玩家) {
        return ((I玩家位移) 玩家).puellamagi$recentMotion();
    }
}
