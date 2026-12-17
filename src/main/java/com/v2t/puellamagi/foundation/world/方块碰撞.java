package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.foundation.rope.绕线路径;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** 读取当前区块的真实碰撞形状，包括半砖、楼梯、栅栏。未加载的区块不可通行。 */
public record 方块碰撞(Player 玩家) implements 绕线路径.障碍 {
    @Override public Optional<AABB> 首个(Vec3 a, Vec3 b) {
        var world = 玩家.level();
        var start = BlockPos.containing(a);
        var end = BlockPos.containing(b);
        if (!world.hasChunksAt(BlockPos.min(start, end), BlockPos.max(start, end)))
            return Optional.of(new AABB(a, b).inflate(1));
        var query = new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, 玩家);
        var hit = world.clip(query);
        if (hit.getType() == HitResult.Type.MISS) return Optional.empty();
        var pos = hit.getBlockPos();
        var shape = query.getBlockShape(world.getBlockState(pos), world, pos);
        for (var box : shape.toAabbs()) {
            var bounds = box.move(pos);
            if (bounds.inflate(1e-5).contains(hit.getLocation())) return Optional.of(bounds);
        }
        return Optional.of(new AABB(pos));
    }

    @Override public boolean 空闲(Vec3 point) {
        var level = 玩家.level();
        if (!level.hasChunkAt(BlockPos.containing(point))) return false;
        var check = AABB.ofSize(point, .01, .01, .01);
        return !level.getBlockCollisions(玩家, check).iterator().hasNext();
    }
}
