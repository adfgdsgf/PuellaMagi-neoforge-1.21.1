package com.v2t.puellamagi.mixin.epitaph;

import com.v2t.puellamagi.system.replay.recording.录制管理器;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 录制期·方块变化真值采样（地基重浇 R1）
 *
 * 为什么挂在这里：
 *   MC 中所有方块变化——玩家挖/放、随机tick（如被遮挡的草变泥土）、活塞推动、
 *   水流蔓延、红石连锁——最终都汇聚到唯一物理入口 LevelChunk.setBlockState。
 *   在这里拦截 = 在方块变化的"本质"处采样，自然捕获全部变化，无需穷举事件类型，
 *   也不必每帧轮询整个区域。这是逻辑驱动，取代原先只监听玩家事件的录制方式
 *   （那种方式漏掉了一切自然变化，正是"草变泥土"BUG 的根因）。
 *
 * 触发者归属：
 *   本 Mixin 不判断"是谁触发的"，触发者由 EpitaphRecordOperatorMixin 在玩家操作
 *   期间写入 ThreadLocal；自然变化不经过玩家操作 → 触发者为 null（本就该如此）。
 *
 * 性能 & 客户端隔离：
 *   - 无活跃录制会话时第一行立即返回，平时零开销。
 *   - 单机环境客户端与服务端共享 static 会话表，靠 getLevel() instanceof ServerLevel
 *     排除客户端维度，绝不会把客户端的方块变化误录进去。
 */
@Mixin(LevelChunk.class)
public abstract class EpitaphRecordBlockChangeMixin {

    @Shadow
    public abstract Level getLevel();

    /**
     * setBlockState 返回被替换掉的旧方块状态；状态未变化时返回 null。
     * 在 RETURN 处同时拿到 新态（入参 state）与 旧态（返回值），转交录制管理器。
     */
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void puellamagi$recordBlockChange(BlockPos pos, BlockState state, boolean isMoving,
                                              CallbackInfoReturnable<BlockState> cir) {
        // 无活跃录制 → 立即返回（性能保护）
        if (!录制管理器.有活跃录制()) return;

        BlockState 旧态 = cir.getReturnValue();
        // 返回 null 或新旧态相同 → 没有实际变化
        if (旧态 == null || 旧态 == state) return;

        // 只在服务端维度录制（排除单机客户端维度）
        if (!(getLevel() instanceof ServerLevel serverLevel)) return;

        录制管理器.捕获方块变化(serverLevel, pos.immutable(), 旧态, state);
    }
}
