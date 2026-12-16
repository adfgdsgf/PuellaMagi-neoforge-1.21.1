package com.v2t.puellamagi.system.adaptation;

import net.minecraft.server.level.ServerPlayer;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 管理玩家的临界保护状态（生命恢复满级后的死亡缓冲）。 */
public final class 临界保护状态 {
    private static final Map<UUID, Long> 保护结束时间 = new ConcurrentHashMap<>();

    private 临界保护状态() {}

    /** 检查玩家是否处于临界保护期内。 */
    public static boolean 是否保护中(ServerPlayer 玩家) {
        Long 结束时间 = 保护结束时间.get(玩家.getUUID());
        if (结束时间 == null) return false;
        long 当前时间 = 玩家.level().getGameTime();
        if (当前时间 >= 结束时间) {
            保护结束时间.remove(玩家.getUUID());
            return false;
        }
        return true;
    }

    /** 激活玩家的临界保护，返回是否成功激活（如果已在保护中则失败）。 */
    public static boolean 激活保护(ServerPlayer 玩家, long 持续tick) {
        if (是否保护中(玩家)) return false;
        long 当前时间 = 玩家.level().getGameTime();
        保护结束时间.put(玩家.getUUID(), 当前时间 + 持续tick);
        return true;
    }

    /** 清理指定玩家的临界保护状态（用于下线或死亡）。 */
    public static void 清理玩家(UUID 玩家UUID) {
        保护结束时间.remove(玩家UUID);
    }

    /** 清理所有临界保护状态（用于服务器关闭）。 */
    public static void 清理全部() {
        保护结束时间.clear();
    }
}
