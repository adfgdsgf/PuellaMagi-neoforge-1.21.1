package com.v2t.puellamagi.system.heartseed.weave.anchor;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;

import java.util.Optional;

public final class 线端选取 {
    private 线端选取() {}

    /** 两个端点遵循同一套实体归属、视距和方块遮挡规则。 */
    public static Optional<线端> 瞄准(ServerPlayer p, double reach, 线端 exclude) {
        var eye = p.getEyePosition();
        var end = eye.add(p.getLookAngle().scale(reach));
        var level = p.serverLevel();
        var a = BlockPos.containing(eye);
        var b = BlockPos.containing(end);
        if (!level.hasChunksAt(BlockPos.min(a, b), BlockPos.max(a, b))) return Optional.empty();
        var wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.isInside()) return Optional.empty();
        线端 nearest = wall.getType() == HitResult.Type.BLOCK ? 方块锚点.命中(wall) : null;
        var stop = wall.getLocation();
        double best = eye.distanceToSqr(stop);
        for (var e : level.getEntities(p, new AABB(eye, stop).inflate(.5), e -> 实体锚点.可连接(p, e))) {
            var endpoint = new 实体锚点(e.getUUID());
            if (endpoint.equals(exclude)) continue;
            var box = e.getBoundingBox();
            // 掉落物碰撞箱很小，放宽准星容差，但不越过墙面选择目标。
            var aim = box.inflate(Math.max(e.getPickRadius(), .16));
            var hit = aim.contains(eye) ? eye : aim.clip(eye, stop).orElse(null);
            if (hit == null || eye.distanceToSqr(hit) >= best || !p.hasLineOfSight(e)) continue;
            best = eye.distanceToSqr(hit);
            nearest = endpoint;
        }
        return Optional.ofNullable(nearest);
    }
}
