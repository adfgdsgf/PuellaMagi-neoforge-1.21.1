package com.v2t.puellamagi.client.transformation.model;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 本机使用游戏选中的命中点。远端只有同步的视线和挥手状态，以实际可交互距离估算。 */
record 操作目标(Vec3 point, boolean entity) {
    static 操作目标 pick(AbstractClientPlayer player) {
        var mc = Minecraft.getInstance();
        HitResult hit = player == mc.player && mc.getCameraEntity() == player ? mc.hitResult : trace(player);
        if (hit == null || hit.getType() == HitResult.Type.MISS) return null;
        boolean entity = hit.getType() == HitResult.Type.ENTITY;
        double range = entity ? player.entityInteractionRange() : player.blockInteractionRange();
        if (player.getEyePosition().distanceToSqr(hit.getLocation()) > range * range + 1e-4) return null;
        return new 操作目标(hit.getLocation(), entity);
    }

    private static HitResult trace(AbstractClientPlayer player) {
        var block = player.pick(player.blockInteractionRange(), 1, false);
        var eye = player.getEyePosition();
        double range = player.entityInteractionRange();
        if (block.getType() != HitResult.Type.MISS) range = Math.min(range, eye.distanceTo(block.getLocation()));
        var ray = player.getViewVector(1).scale(range);
        var entity = ProjectileUtil.getEntityHitResult(player, eye, eye.add(ray),
                player.getBoundingBox().expandTowards(ray).inflate(1), e -> !e.isSpectator() && e.isPickable(), range * range);
        return entity == null ? block : entity;
    }
}
