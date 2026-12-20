package com.v2t.puellamagi.system.heartseed.weave.anchor;

import com.v2t.puellamagi.system.interaction.牵动规则;
import com.v2t.puellamagi.foundation.geometry.表面坐标;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

record 实体锚点(UUID 目标, Vec3 局部) implements 线端 {
    @Override public 线端 主体() { return new 实体锚点(目标,Vec3.ZERO); }

    @Override public boolean 已消失(ServerPlayer p,Entity previous) {
        var entity=p.serverLevel().getEntity(目标);
        if(entity==null && previous!=null && 目标.equals(previous.getUUID())) entity=previous;
        if(entity==null) return false;
        var reason=entity.getRemovalReason();
        if(reason!=null) return reason==Entity.RemovalReason.KILLED
                || reason==Entity.RemovalReason.DISCARDED && !(entity instanceof ServerPlayer);
        return !entity.isAlive();
    }

    @Override public Optional<落点> 解析(ServerPlayer p) {
        var target = p.serverLevel().getEntity(目标);
        return target != null && 牵动规则.可牵动(p, target)
                ? Optional.of(new 落点(表面坐标.位置(target,局部,1), Optional.of(target))) : Optional.empty();
    }
}
