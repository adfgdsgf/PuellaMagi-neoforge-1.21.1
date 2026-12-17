package com.v2t.puellamagi.system.physics;

import com.v2t.puellamagi.core.config.通用配置;
import com.v2t.puellamagi.util.方块破坏工具;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/** 短期冲击裂纹按坐标聚合，换方块、卸载或超时清空。纯表现的裂纹不可转成真实破坏进度。 */
final class 方块损伤表 {
    private record 裂纹(int id, BlockState 状态, double 比例, boolean 可破坏, long 到期) {}
    private final Map<BlockPos, 裂纹> 记录 = new HashMap<>();
    private int 编号;

    boolean 为空() { return 记录.isEmpty(); }

    void 承受(ServerPlayer owner, BlockPos pos, BlockState state, double amount, boolean enabled) {
        var level = owner.serverLevel();
        if (!level.hasChunkAt(pos) || level.getBlockState(pos) != state || state.hasBlockEntity()) return;
        var previous = 记录.get(pos);
        int id = previous == null ? --编号 : previous.id;
        double total = amount + (previous != null && previous.状态 == state && previous.可破坏 == enabled ? previous.比例 : 0);
        if (total >= 1 && enabled) {
            记录.remove(pos);
            level.destroyBlockProgress(id, pos, -1);
            方块破坏工具.撞碎(owner, pos, state, enabled);
            return;
        }
        记录.put(pos, new 裂纹(id, state, Math.min(total, 1), enabled, level.getGameTime() + 通用配置.损伤保留刻数.get()));
        level.destroyBlockProgress(id, pos, Math.min(9, (int) (10 * total)));
    }

    void 清理(ServerLevel level) {
        记录.entrySet().removeIf(entry -> {
            var pos = entry.getKey();
            var mark = entry.getValue();
            if (level.getGameTime() < mark.到期 && level.hasChunkAt(pos) && level.getBlockState(pos) == mark.状态) return false;
            level.destroyBlockProgress(mark.id, pos, -1);
            return true;
        });
    }
}
