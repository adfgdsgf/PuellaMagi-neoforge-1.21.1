package com.v2t.puellamagi.mixin.epitaph;

import com.v2t.puellamagi.system.replay.recording.录制管理器;
import com.v2t.puellamagi.system.replay.recording.方块实体变化采样器;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 方块实体内容变化 → 录制采样入口（只拦截转发，不含业务逻辑）
 *
 * <h3>为什么挂在这里</h3>
 * <p>{@code setChanged()} 是方块实体「我的内容改了」的通知出口。挂在这里，录制期就不必
 * 每 tick 去把范围内所有方块实体翻一遍问「你变了吗」——变了的自己会来说一声。
 * 这与方块变化采样（{@link EpitaphRecordBlockChangeMixin} 挂在 {@code setBlockState}）
 * 是同一个范式：<b>在变化发生处被动接住</b>。</p>
 *
 * <h3>为什么这里必须极廉价</h3>
 * <p>本方法被调用得极其频繁（任何容器动一下、熔炉每 tick 烧一格都会调）。
 * 故这里<b>只登记位置</b>，序列化与比对全部推迟到本 tick 结算时统一做
 * （详见 {@link 方块实体变化采样器} 的说明）。第一道守卫是「当前有没有人在录制」，
 * 没录制时立即返回，平时游戏零负担。</p>
 *
 * <h3>职责边界</h3>
 * <p>不判断范围、不判断是否真的变了、不判断触发者——这些全归采样器。
 * 本类若开始做判断，就等于把采样逻辑劈成两半，将来必然两边不一致。</p>
 */
@Mixin(BlockEntity.class)
public abstract class EpitaphRecordBlockEntityChangeMixin {

    @Inject(method = "setChanged", at = @At("TAIL"))
    private void puellamagi$sampleBlockEntityChange(CallbackInfo ci) {
        // 无人录制时立即返回（平时游戏零负担）
        if (!录制管理器.有活跃录制()) {
            return;
        }

        BlockEntity self = (BlockEntity) (Object) this;
        Level level = self.getLevel();

        // 只关心服务端世界（录制账本是服务端权威）
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        方块实体变化采样器.标记变化(serverLevel, self.getBlockPos());
    }
}
