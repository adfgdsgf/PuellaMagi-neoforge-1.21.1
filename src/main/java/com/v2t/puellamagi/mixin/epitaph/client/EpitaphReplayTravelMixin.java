package com.v2t.puellamagi.mixin.epitaph.client;

import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 墓志铭回放·本体精确帧驱动 — 拦截本体移动物理（尝试I）
 *
 * <p><b>为什么需要它（尝试 G/H 实测对照得出的根因）</b>：</p>
 * <ul>
 *   <li>尝试H：cancel 整个 tick → 位置精确，但 MC 原生 {@code calculateEntityAnimation}（走路动画）
 *       不跑、渲染插值状态全停 → <b>顿</b>。</li>
 *   <li>结论：流畅的<b>必要条件 = 不 cancel tick</b>，让原生 tick 维护全部动画/渲染状态。</li>
 * </ul>
 *
 * <p>于是 {@link EpitaphReplayClientLevelMixin} 本体分支改成<b>不 cancel tick</b>：先精确 {@code setPos}/{@code setYRot}，
 * 再让 {@code localPlayer.tick()} 原生运行（动画流畅）。但 tick 内会调 {@link LivingEntity#travel}
 * 做重力/碰撞 {@code move()}，<b>会覆盖刚设好的精确位置</b>。</p>
 *
 * <p><b>本 Mixin 的职责</b>：只在"回放本体精确帧驱动"时 cancel 掉 {@code travel} 这一小段，
 * 挡住重力/碰撞覆盖精确位置。<b>只挡移动物理，不碰 tick 其余部分</b>（动画、渲染状态维护照常跑）→ 精确 + 流畅兼得。</p>
 *
 * <p>判定三条同时成立才挡（与本体分支完全一致，避免误伤怪物/其他玩家）：
 * ①本体纯帧实验开启 ②this 是本地玩家本体 ③该实体在帧表中（被控制）。</p>
 */
@Mixin(LivingEntity.class)
public abstract class EpitaphReplayTravelMixin {

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void epitaph$blockTravelForExactReplay(Vec3 travelVector, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;

        // 仅客户端本地玩家本体
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || self != mc.player) {
            return;
        }

        // 仅"本体精确帧驱动"模式下、且本体被帧控制时挡掉移动物理
        if (客户端复刻管理器.是否本体纯帧实验()
                && 客户端复刻管理器.实体是否被控制(self.getUUID())) {
            // 位置已由 应用到活体 的 setPos 精确设好——挡掉 travel，重力/碰撞不再覆盖它。
            ci.cancel();
        }
    }
}
