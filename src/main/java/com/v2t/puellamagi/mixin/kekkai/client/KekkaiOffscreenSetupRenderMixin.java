package com.v2t.puellamagi.mixin.kekkai.client;

import com.v2t.puellamagi.kekkai.client.切换后地形接管;
import com.v2t.puellamagi.kekkai.client.离屏渲染上下文;
import com.v2t.puellamagi.kekkai.client.离屏可见区块发现;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 同步填充离屏世界与切换后首帧使用的可见区段表。
 * 离屏渲染独立设置区块网格和调度相机，切换后在原版准备结束时覆盖可见区段表。
 * 原版随后在 renderLevel 内根据可见区段表编译脏区段。
 */
@Mixin(LevelRenderer.class)
public abstract class KekkaiOffscreenSetupRenderMixin {

    @Shadow
    private ClientLevel level;

    /**
     * 离屏渲染这一遍：整段替换原版。
     */
    @Inject(
            method = "setupRender(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;ZZ)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void puellamagi$离屏时接管可见区块(
            Camera 摄像机, Frustum 视锥, boolean 有强制视锥, boolean 是旁观者,
            CallbackInfo ci) {

        Vec3 相机位 = 离屏渲染上下文.获取相机位();
        if (相机位 == null) {
            // 绝大多数帧走这里（含主画面），原版逻辑原样执行。
            return;
        }
        if (level == null) {
            return;
        }

        LevelRenderer 自己 = (LevelRenderer) (Object) this;
        自己.getSectionRenderDispatcher().setCamera(相机位);
        离屏可见区块发现.重算(自己, level, 相机位, 视锥);

        // 离屏使用同步发现结果，避免原版根据主世界玩家坐标重新排列网格。
        ci.cancel();
    }

    /**
     * 世界切换后那几帧：<b>不</b>取消原版，只覆写它留下的可见表。
     *
     * <p>此时原版已经更新网格与调度器，相机位置与当前世界一致。</p>
     */
    @Inject(
            method = "setupRender(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;ZZ)V",
            at = @At("RETURN")
    )
    private void puellamagi$切换后接管可见区块(
            Camera 摄像机, Frustum 视锥, boolean 有强制视锥, boolean 是旁观者,
            CallbackInfo ci) {

        // 离屏那一遍已经在 HEAD 处被取消，不会走到这里；这个判断是为了
        // 万一将来 HEAD 那侧改成不取消时，两处不会重复算一遍。
        if (离屏渲染上下文.获取相机位() != null) {
            return;
        }
        if (level == null) {
            return;
        }
        LevelRenderer 自己 = (LevelRenderer) (Object) this;
        if (!切换后地形接管.应接管(自己)) {
            return;
        }

        // 用摄像机自己的位置：此刻玩家与摄像机都已在新世界里。
        离屏可见区块发现.重算(自己, level, 摄像机.getPosition(), 视锥);
    }
}
