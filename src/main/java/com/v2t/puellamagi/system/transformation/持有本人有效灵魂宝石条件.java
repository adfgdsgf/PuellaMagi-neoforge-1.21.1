package com.v2t.puellamagi.system.transformation;

import com.v2t.puellamagi.api.类型定义.I变身条件;
import com.v2t.puellamagi.system.soulgem.灵魂宝石管理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 灵魂宝石类变身条件。
 * 只允许玩家主手或副手持有本人当前有效的灵魂宝石。
 */
public enum 持有本人有效灵魂宝石条件 implements I变身条件 {
    INSTANCE;

    @Override public String 失败提示键() {
        return "message.puellamagi.transform_fail_gem";
    }

    @Override public boolean 满足(Player 玩家) {
        if (!(玩家 instanceof ServerPlayer 服务端玩家)) return false;
        return 灵魂宝石管理器.是有效灵魂宝石(
                服务端玩家.getMainHandItem(), 服务端玩家
        ) || 灵魂宝石管理器.是有效灵魂宝石(
                服务端玩家.getOffhandItem(), 服务端玩家
        );
    }
}
