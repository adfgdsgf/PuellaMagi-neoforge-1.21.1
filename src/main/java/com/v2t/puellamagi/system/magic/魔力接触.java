package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.system.team.队伍管理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** 将魔力作用到其他生物前，统一检查阵营与玩家间交互许可。 */
public final class 魔力接触 {
    private 魔力接触() {}

    public static boolean 可作用(ServerPlayer p,LivingEntity 目标) {
        if(p==目标 || p.isAlliedTo(目标)) return false;
        return !(目标 instanceof Player other) || (p.canHarmPlayer(other)
                && !队伍管理器.是否同队(p.server,p.getUUID(),other.getUUID()));
    }
}
