package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.三角面;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** 读取当前区块的真实碰撞形状，包括半砖、楼梯、栅栏。未加载的区块不可通行。 */
public record 方块碰撞(Player 玩家) implements 碰撞场景 {
    private static final double 查询容差 = 1e-5;

    @Override public double 滑度(Vec3 surface) {
        var pos=BlockPos.containing(surface);
        var world=玩家.level();
        return world.hasChunkAt(pos) ? world.getBlockState(pos).getFriction(world,pos,玩家) : 碰撞场景.super.滑度(surface);
    }

    @Override public boolean 可查询(AABB 范围) {
        var 世界=玩家.level();
        var 边界=世界.getWorldBorder();
        return 范围.minY>=世界.getMinBuildHeight() && 范围.maxY<=世界.getMaxBuildHeight()
                && 范围.minX>=边界.getMinX() && 范围.maxX<=边界.getMaxX()
                && 范围.minZ>=边界.getMinZ() && 范围.maxZ<=边界.getMaxZ() && 已加载(范围);
    }

    public boolean 已加载(AABB 范围) {
        return 玩家.level().hasChunksAt(BlockPos.containing(范围.minX, 范围.minY, 范围.minZ),
                BlockPos.containing(范围.maxX, 范围.maxY, 范围.maxZ));
    }

    public boolean 可放置(球组 形,Vec3 中心) {
        var 区域=形.范围(中心);
        if(!已加载(区域)) return false;
        for(var 块:玩家.level().getBlockCollisions(玩家,区域))
            for(var 盒:块.toAabbs()) if(形.相交(中心,盒)) return false;
        return true;
    }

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
            if (bounds.inflate(查询容差).contains(hit.getLocation())) return Optional.of(bounds);
        }
        return Optional.of(new AABB(pos));
    }

    @Override public void 收集(AABB area, java.util.function.Consumer<AABB> sink) {
        for (var shape : 玩家.level().getBlockCollisions(玩家,area))
            shape.forAllBoxes((x,y,z,u,v,w) -> sink.accept(new AABB(x,y,z,u,v,w)));
    }

    @Override public boolean 遮挡(三角面 sweep) {
        var level = 玩家.level();
        var area = sweep.包围盒().inflate(查询容差);
        if (!已加载(area)) return true;
        for (var shape : level.getBlockCollisions(玩家,area))
            for (var box : shape.toAabbs()) if (sweep.相交(box)) return true;
        return false;
    }

    @Override public boolean 空闲(Vec3 point) {
        var level = 玩家.level();
        if (!level.hasChunkAt(BlockPos.containing(point))) return false;
        var check = AABB.ofSize(point, .01, .01, .01);
        return !level.getBlockCollisions(玩家, check).iterator().hasNext();
    }
}
