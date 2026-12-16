package com.v2t.puellamagi.mixin.prediction;

import com.v2t.puellamagi.client.prediction.预测握手修复器;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 方块预测握手修复 —— 预测期结束的挂钩点
 *
 * <p>纯拦截转发：判断与执行都在 {@link 预测握手修复器}，本类只负责
 * 「在正确的时机把控制权交给它」。</p>
 *
 * <h3>为什么挂在 {@code close()} 而不是拦包当场</h3>
 * <p>{@code close()} 由 {@code startPrediction} 的 try-with-resources 触发，
 * 其 TAIL 是「{@code isPredicting} 刚被置 false」的第一时刻。
 * 在此结算，回写方块不会再被记进预测账本；若在拦包当场（仍在预测期内）结算，
 * 回写会生成一条记着错误态的新悬空账目，反而更糟。详见修复器类注释。</p>
 *
 * <p>同时此刻仍在同一 tick、渲染之前 → 被撤销的错状态存在 0 帧，肉眼不可见。</p>
 */
@Mixin(BlockStatePredictionHandler.class)
public class BlockPredictionHandshakeMixin {

    @Inject(method = "close", at = @At("TAIL"))
    private void puellamagi$repairCancelledHandshake(CallbackInfo ci) {
        int 序号 = 预测握手修复器.取出待修复序号();
        if (序号 < 0) {
            return;
        }

        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }

        // 本地补上那条永远不会到达的确认：结算账本 → 权威态终于能写进世界
        ((BlockStatePredictionHandler) (Object) this).endPredictionsUpTo(序号, level);
    }
}
