package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.foundation.physics.接触运动;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 只认原版碰撞求解后实际贴住的实体面，避免把擦过的地面、台阶和相邻空气当作墙。 */
record 撞击面(BlockPos 方块, 接触运动 运动) {
    private static final double 容差 = 1e-6;

    static 撞击面 寻找(ServerLevel level, Entity e, Vec3 velocity, Vec3 wanted, Vec3 actual, double threshold) {
        var box = e.getBoundingBox().move(actual);
        撞击面 best = null;
        for (var axis : Direction.Axis.values()) {
            double speed = velocity.get(axis);
            double moved = actual.get(axis);
            // 下落由原版落地流程结算。原本就抵着墙持续施压也不是新的撞击。
            if (Math.abs(speed) <= threshold || (axis == Direction.Axis.Y && speed < 0)
                    || speed * moved <= 0 || Math.abs(wanted.get(axis) - moved) < 容差) continue;
            if (best != null && best.运动.法向速度() >= Math.abs(speed)) continue;
            var normal = Vec3.ZERO.with(axis, Math.signum(speed));
            var pos = 接触方块(level, e, box, normal);
            if (pos != null) best = new 撞击面(pos, 接触运动.计算(velocity, Vec3.ZERO, normal));
        }
        return best;
    }

    private static BlockPos 接触方块(ServerLevel level, Entity e, AABB box, Vec3 normal) {
        var probe = box.deflate(容差).move(normal.scale(2 * 容差));
        var start = BlockPos.containing(probe.minX, probe.minY, probe.minZ).below();
        var end = BlockPos.containing(probe.maxX, probe.maxY, probe.maxZ);
        var ctx = CollisionContext.of(e);
        var center = box.getCenter();
        BlockPos best = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var pos : BlockPos.betweenClosed(start, end)) {
            if (!level.hasChunkAt(pos)) continue;
            var shape = level.getBlockState(pos).getCollisionShape(level, pos, ctx);
            for (var part : shape.toAabbs()) {
                var world = part.move(pos);
                if (!world.intersects(probe) || world.intersects(box.deflate(容差))) continue;
                double dist = world.distanceToSqr(center);
                if (dist < nearest) {
                    nearest = dist;
                    best = pos.immutable();
                }
            }
        }
        return best;
    }
}
