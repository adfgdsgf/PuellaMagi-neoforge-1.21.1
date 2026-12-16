package com.v2t.puellamagi.system.recovery;

import com.v2t.puellamagi.system.death.死亡抑制管理器;
import net.minecraft.server.level.ServerPlayer;

/** 通用回血执行器：只负责按给定数值恢复生命，不绑定任何能力体系。 */
public final class 通用回血处理器 {
    private 通用回血处理器() {}

    public static boolean 执行(ServerPlayer 玩家, float 回血量) {
        if (回血量 <= 0.0F || !Float.isFinite(回血量)) return false;
        float 当前生命 = 玩家.getHealth();
        float 最大生命 = 玩家.getMaxHealth();
        if (当前生命 >= 最大生命) return false;

        float 实际回血量 = Math.min(回血量, 最大生命 - 当前生命);
        if (当前生命 <= 0.0F) {
            if (!死亡抑制管理器.是否抑制死亡(玩家)) return false;
            玩家.setHealth(实际回血量);
        } else {
            玩家.heal(实际回血量);
        }
        return 玩家.getHealth() > 当前生命;
    }
}
