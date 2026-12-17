package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.core.config.斩击配置;
import com.v2t.puellamagi.foundation.geometry.区间;
import com.v2t.puellamagi.foundation.world.方块破坏工具;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.HashSet;
import java.util.Set;

/** 每个波前先处理方块，不能切开的碰撞面只遮挡对应的区段。 */
final class 方块切断处理器 {
    private final Set<BlockPos> 已尝试 = new HashSet<>();

    void 处理(ServerPlayer owner, 斩击体积.波前 front, 波有效区间 visible) {
        var level = owner.serverLevel();
        var blade = front.刀面();
        var origin = owner.blockPosition();
        var context = CollisionContext.of(owner);
        // 斜向长条分成短段查询，避免扫描整个外接立方体。
        var visited = new HashSet<BlockPos>();
        for (var ratio : visible.有效段()) {
            var span = front.展开(ratio);
            for (double x = span.左(); x < span.右(); x += 2) {
                var region = blade.包围盒(new 区间(x, Math.min(x + 2, span.右())));
                var low = BlockPos.containing(region.minX, region.minY, region.minZ).below();
                var high = BlockPos.containing(region.maxX, region.maxY, region.maxZ);
                for (var pos : BlockPos.betweenClosed(low, high)) {
                    if (!visited.add(pos.immutable())) continue;
                    if (!level.hasChunkAt(pos)) {
                        blade.扫过(new AABB(pos), front.跨度()).ifPresent(hit -> visible.遮挡(front.比例(hit)));
                        continue;
                    }
                    var state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    var shape = state.getCollisionShape(level, pos, context);
                    if (shape.isEmpty()) continue;
                    for (var part : shape.toAabbs()) {
                        var cut = blade.扫过(part.move(pos), front.跨度());
                        if (cut.isEmpty()) continue;
                        var hit = front.比例(cut.get());
                        if (!visible.可见(hit)) continue;
                        boolean foot = pos.getX() == origin.getX() && pos.getZ() == origin.getZ()
                                && Math.abs(pos.getY() - origin.getY()) <= 1;
                        if (!foot && 已尝试.add(pos.immutable())
                                && 方块破坏工具.能力破坏(owner, pos, state, 斩击配置.破坏方块.get(), false)) break;
                        visible.遮挡(hit);
                        if (visible.是否全空()) return;
                    }
                }
            }
        }
    }
}
