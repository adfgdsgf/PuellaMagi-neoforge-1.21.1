package com.v2t.puellamagi.system.heartseed.weave.anchor;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

public record 方块锚点(BlockPos 方块, Vec3 位置, Vec3 法线) implements 线端 {
    static 方块锚点 命中(BlockHitResult hit) {
        var n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        return new 方块锚点(hit.getBlockPos(), hit.getLocation().add(n.scale(.025)), n);
    }

    public boolean 邻近(方块锚点 other) {
        return 方块.equals(other.方块) && 法线.equals(other.法线) && 位置.distanceTo(other.位置) < .15;
    }

    @Override public boolean 已消失(ServerPlayer p,net.minecraft.world.entity.Entity previous) {
        return p.serverLevel().hasChunkAt(方块) && 解析(p).isEmpty();
    }

    @Override public Optional<落点> 解析(ServerPlayer p) {
        var level = p.serverLevel();
        if (!level.hasChunkAt(方块)) return Optional.empty();
        // 只检查落点下的碰撞面。中间的遮挡由绕线处理，不影响锚点本身。
        var hit = level.clip(new ClipContext(位置, 位置.subtract(法线.scale(.05)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.BLOCK && !hit.isInside() && 方块.equals(hit.getBlockPos())
                ? Optional.of(落点.固定(位置)) : Optional.empty();
    }
}
