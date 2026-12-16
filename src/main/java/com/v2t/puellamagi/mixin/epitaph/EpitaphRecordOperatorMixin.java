package com.v2t.puellamagi.mixin.epitaph;

import com.v2t.puellamagi.system.replay.recording.录制管理器;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 录制期·方块操作者关联（地基重浇 R1）
 *
 * 职责：在玩家"破坏方块 / 使用物品（含放置方块）"期间，把操作者 UUID 写入
 * 录制管理器的 ThreadLocal。这样 EpitaphRecordBlockChangeMixin 在该操作引发的
 * 任何 setBlockState 上，都能从 ThreadLocal 读到正确的触发者。
 *
 * 操作结束（RETURN）立即清除，确保后续的自然方块变化（随机tick等）触发者为 null。
 *
 * 为什么用 destroyBlock + useItemOn 两个入口：
 *   - destroyBlock：玩家挖掘方块的服务端入口
 *   - useItemOn：玩家右键使用物品的服务端入口，方块放置（BlockItem.place）在其调用栈内
 *   两者覆盖玩家造成方块变化的全部路径；二者不互相嵌套，ThreadLocal 简单 set/clear 即可。
 *
 * 性能：set/clear 仅在玩家这两个动作时发生，频率极低，开销可忽略。
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class EpitaphRecordOperatorMixin {

    @Shadow
    @Final
    protected ServerPlayer player;

    // ==================== 破坏方块 ====================

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void puellamagi$destroyBegin(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        录制管理器.设置当前操作者(this.player.getUUID());
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void puellamagi$destroyEnd(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        录制管理器.清除当前操作者();
    }

    // ==================== 使用物品（含放置方块） ====================

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void puellamagi$useBegin(ServerPlayer player, Level level, ItemStack stack,
                                     InteractionHand hand, BlockHitResult result,
                                     CallbackInfoReturnable<InteractionResult> cir) {
        录制管理器.设置当前操作者(player.getUUID());
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void puellamagi$useEnd(ServerPlayer player, Level level, ItemStack stack,
                                   InteractionHand hand, BlockHitResult result,
                                   CallbackInfoReturnable<InteractionResult> cir) {
        录制管理器.清除当前操作者();
    }
}
