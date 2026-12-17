package com.v2t.puellamagi.system.heartseed.weave.anchor;

import com.v2t.puellamagi.system.team.队伍管理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;

import java.util.Optional;
import java.util.UUID;

record 实体锚点(UUID 目标) implements 线端 {
    static boolean 可连接(ServerPlayer p, Entity e) {
        if (e == p || !e.isAlive() || e.isSpectator() || e.isPassenger() || e.hasIndirectPassenger(p)) return false;
        if (e instanceof Player other)
            return !other.isCreative() && p.canHarmPlayer(other) && !p.isAlliedTo(other)
                    && !队伍管理器.是否同队(p.server, p.getUUID(), other.getUUID());
        if (e instanceof ItemEntity item) return item.getTarget() == null || item.getTarget().equals(p.getUUID());
        return (e instanceof LivingEntity && e.isPickable()) || e instanceof AbstractMinecart
                || e instanceof Boat || e instanceof FallingBlockEntity;
    }

    @Override public Optional<落点> 解析(ServerPlayer p) {
        var target = p.serverLevel().getEntity(目标);
        return target != null && 可连接(p, target)
                ? Optional.of(new 落点(target.getBoundingBox().getCenter(), Optional.of(target))) : Optional.empty();
    }
}
