package com.v2t.puellamagi.mixin.epitaph.client;

import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 回放时替换鼠标输入为录制的视角数据
 *
 * 三种状态：
 * 1. 过渡保护中→ cancel鼠标 + 同步位置旧值（传送静默发生）
 * 2. 正常回放中 → Catmull-Rom插值（不同步位置旧值，让MC自己管动画）
 * 3. 结尾保护中 →锁定最后角度 + 同步位置旧值
 *
 * 注意：同步位置旧值只在过渡期/结尾期调用
 * 正常回放中调的话会破坏walkDist/bob的插值 → 手部动画掉帧
 */
@Mixin(MouseHandler.class)
public class EpitaphReplayMouseMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private double accumulatedDX;

    @Shadow
    private double accumulatedDY;

    private static float 最后YRot = 0;
    private static float 最后XRot = 0;

    /**
     * 高密度朝向采样·施加前角度暂存（录制用）
     *
     * <p>turnPlayer 在渲染帧调用、原版会把鼠标 delta 施加到 yRot/xRot。
     * HEAD 存施加前值、TAIL 取差值 → 得到"这一渲染帧真实施加的角度增量"。
     * 直接采最终角度增量而非原始像素 dx/dy → 回放端无需关心灵敏度/鼠标反转设置。</p>
     */
    private float puellamagi$采样前YRot;
    private float puellamagi$采样前XRot;
    private boolean puellamagi$本帧需采样 = false;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void epitaph$replaySmoothedRotation(CallbackInfo ci) {
        // 【高密度朝向采样·采集 HEAD】录制中且本帧不会被回放接管 → 走原版 turnPlayer，
        //   记录施加前角度，待 TAIL 取差。回放接管（下方 ci.cancel 各分支）时不采集——那是放，不是录。
        puellamagi$本帧需采样 = false;
        if (客户端复刻管理器.是否录制中() && !客户端复刻管理器.是否需要接管()) {
            LocalPlayer 本地 = this.minecraft.player;
            if (本地 != null) {
                puellamagi$采样前YRot = 本地.getYRot();
                puellamagi$采样前XRot = 本地.getXRot();
                puellamagi$本帧需采样 = true;
            }
        }
        // 【本体纯帧实验】本体朝向由 驱动本体精确(aiStep TAIL) 每tick精确设，真实鼠标必须屏蔽，
        // 否则玩家晃鼠标→turnPlayer改朝向 与 帧驱动设回的朝向 每tick打架→画面抖。
        //
        // ⚠ 接管条件不能用 是否需要接管()：那是为"输入回放"设计的(=过渡保护||输入回放活跃||结尾保护)，
        //   而本体纯帧模式不走输入回放、这三者恒 false → 是否需要接管() 恒 false → 鼠标漏放行 → 抖。
        //   正确判定：本体纯帧实验开启 且 本体被帧控制（与 ClientLevel/Travel/aiStep 各处分支一致）。
        if (客户端复刻管理器.是否本体纯帧实验()) {
            net.minecraft.client.player.LocalPlayer 本体 = this.minecraft.player;
            if (本体 != null && 客户端复刻管理器.实体是否被控制(本体.getUUID())) {
                ci.cancel();
                this.accumulatedDX = 0;
                this.accumulatedDY = 0;
                // 【M4·渲染帧覆盖 yRot 方向·二次失败后停用，回退 M3 基线】
                //   两次失败：①直接覆盖→掉帧 ②双槽节奏→仍甩且位置奇怪。
                //   根因（设计层，非参数）：在 turnPlayer(渲染帧) 覆盖 yRot/yRotO 与 yBob/HandSwayFix 的插值机制冲突——
                //   yBob 是 tick 粒度更新（一 tick 一大跳），在渲染帧把 yRot 改平滑根本影响不了 tick 级的 yBob，
                //   且强设 yRotO=hy 破坏了 getViewYRot=rotLerp(yRotO,yRot) 的插值基准 → sway 两边基准错位 → 甩+位置乱。
                //   ⇒ 高密度样本应作用于 yBob/sway 的渲染插值，而非覆盖 yRot。待重新设计，此处暂停用。
                //   M1-M3 数据通路（采集/上报/下发/存）保留，未来重做直接取用。
                return;
            }
        }

        // §19 修正：分身回放期本体<b>照常</b>走输入回放视角插值（本体朝向跟录制走），
        // 第一人称手臂朝向才正确。相机虽锁分身，但本体自身视角由其输入帧驱动，不在此屏蔽。
        if (!客户端复刻管理器.是否需要接管()) {
            return;
        }

        //时间删除中：放行鼠标，让玩家自由转视角
        if (客户端复刻管理器.是否时间删除自由()) {
            return;
        }

        ci.cancel();
        this.accumulatedDX = 0;
        this.accumulatedDY = 0;

        LocalPlayer player = this.minecraft.player;
        if (player == null) return;

        if (客户端复刻管理器.本地玩家是否输入回放中()) {
            // === 正常回放：Catmull-Rom插值 ===
            // 不调同步位置旧值 — MC自己管walkDist/bob的插值
            float pt = this.minecraft.getTimer().getGameTimeDeltaPartialTick(false);
            float interpY = 客户端复刻管理器.获取视角插值YRot(pt);
            float interpX = 客户端复刻管理器.获取视角插值XRot(pt);

            if (Float.isNaN(interpY) || Float.isNaN(interpX)) return;

            player.setYRot(interpY);
            player.yRotO = interpY;
            player.setXRot(interpX);
            player.xRotO = interpX;
            player.setYHeadRot(interpY);
            player.yHeadRotO = interpY;

            最后YRot = interpY;
            最后XRot = interpX;

        } else if (客户端复刻管理器.是否过渡保护中()) {
            // === 过渡保护：不改角度，同步位置旧值 ===
            player.yRotO = player.getYRot();
            player.xRotO = player.getXRot();
            player.yHeadRotO = player.getYHeadRot();

            客户端复刻管理器.同步位置旧值(player);
        } else if (客户端复刻管理器.是否结尾保护中()) {
            // === 结尾保护：锁定最后角度 + 同步位置旧值 ===
            player.setYRot(最后YRot);
            player.yRotO = 最后YRot;
            player.setXRot(最后XRot);
            player.xRotO = 最后XRot;
            player.setYHeadRot(最后YRot);
            player.yHeadRotO = 最后YRot;

            客户端复刻管理器.同步位置旧值(player);
        }
    }

    /**
     * 高密度朝向采样·采集 TAIL：原版已施加完角度，取"本帧角度增量"存入样本队列。
     * 与 HEAD 配对；仅在 puellamagi$本帧需采样 为真时执行，回放/无玩家帧自然跳过。
     */
    @Inject(method = "turnPlayer", at = @At("TAIL"))
    private void epitaph$sampleHighDensityRotation(CallbackInfo ci) {
        if (!puellamagi$本帧需采样) return;
        puellamagi$本帧需采样 = false;

        LocalPlayer 本地 = this.minecraft.player;
        if (本地 == null) return;

        // yaw 环绕：用 wrapDegrees 取最短弧增量（穿越 ±180 也得小值），与回放端累加口径一致。
        float yaw增量 = Mth.wrapDegrees(本地.getYRot() - puellamagi$采样前YRot);
        float pitch增量 = 本地.getXRot() - puellamagi$采样前XRot;

        // 全零帧也采（占位），保证回放端样本数=渲染帧数、曲线时间轴不塌缩。
        客户端复刻管理器.采集视角样本(yaw增量, pitch增量);
    }
}
