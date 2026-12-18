package com.v2t.puellamagi.system.heartseed.weave.anchor;

import com.v2t.puellamagi.system.interaction.牵动规则;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.UUID;

record 实体锚点(UUID 目标) implements 线端 {
    @Override public Optional<落点> 解析(ServerPlayer p) {
        var target = p.serverLevel().getEntity(目标);
        return target != null && 牵动规则.可牵动(p, target)
                ? Optional.of(new 落点(target.getBoundingBox().getCenter(), Optional.of(target))) : Optional.empty();
    }
}
