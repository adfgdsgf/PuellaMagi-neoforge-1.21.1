package com.v2t.puellamagi.system.interaction;

import com.v2t.puellamagi.system.team.队伍管理器;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** 谁能被玩家施加外力。队伍与归属属于交互许可，物理层只处理受力。 */
public final class 牵动规则 {
    private 牵动规则() {}

    public static boolean 可牵动(ServerPlayer p, Entity e) {
        if (e == p || !e.isAlive() || e.isSpectator() || e.isPassenger() || e.hasIndirectPassenger(p)) return false;
        if (e instanceof Player other)
            return !other.isCreative() && p.canHarmPlayer(other) && !p.isAlliedTo(other)
                    && !队伍管理器.是否同队(p.server, p.getUUID(), other.getUUID());
        if (e instanceof ItemEntity item) return item.getTarget() == null || item.getTarget().equals(p.getUUID());
        return (e instanceof LivingEntity && e.isPickable()) || e instanceof AbstractMinecart
                || e instanceof Boat || e instanceof FallingBlockEntity;
    }
}
