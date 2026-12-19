package com.v2t.puellamagi.system.heartseed.cost;

import com.v2t.puellamagi.system.ability.玩家能力;
import net.minecraft.server.level.ServerPlayer;

/** 现阶段假定环境足以维持已成形的结构。引出、追加和主动操纵仍须由变身者支付。 */
public final class 环境供能 {
    private 环境供能() {}
    public static boolean 接管(ServerPlayer 主体) {
        return 主体.isFakePlayer() || !玩家能力.是否已变身(主体);
    }
}
