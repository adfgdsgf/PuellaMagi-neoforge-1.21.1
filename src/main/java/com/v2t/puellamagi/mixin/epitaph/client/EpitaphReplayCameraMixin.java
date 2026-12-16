package com.v2t.puellamagi.mixin.epitaph.client;

import com.v2t.puellamagi.system.replay.client.回放视角平滑工具;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 墓志铭回放·第三人称相机绕身朝向插值（尝试 I-n，相机层真正根因修复）。
 *
 * <p><b>诊断数据铁证(200帧)</b>：本体站着没动(pos Δ全程=0)，但<b>相机位置每个客户端tick猛跳一大步</b>
 * (实测单tick Δ最大≈1.2格)，同一tick的多个渲染帧内相机位置/朝向纹丝不动，仅在tick边界整体跳变
 * → 画面每50ms猛地平移+转向一下 = 肉眼"狂抖"。这解释了"模型固定仍抖"——模型真没动，是<b>相机在抖</b>。</p>
 *
 * <p><b>直接根因</b>：第三人称相机在 {@link Camera#setup} 里要"绕到玩家身后某点"，
 * 该绕身位置依赖 {@code entity.getViewYRot/getViewXRot(partialTick)} 给的朝向。
 * 回放本体的这对方法<b>不插值</b>(诊断:getViewY 恒等于当前帧终点 yRot)——
 * 早期方案(已删 EpitaphReplayViewRotMixin)用 {@code @Inject} 钉 {@code Entity.getViewYRot}
 * 想补此插值，但一直 silent fail(同 I-d)，从未拦到相机内部的实际调用。
 * 于是相机用每tick跳变的朝向算绕身位置 → 相机位置每tick跳 → 抖。</p>
 *
 * <p><b>本修法(精准命中、不再 silent fail)</b>：用 {@link Redirect} 直接拦截 {@code Camera.setup} 内部
 * 对 {@code getViewYRot/getViewXRot} 的<b>那两次调用</b>(字节码 INVOKE 级精准命中，不依赖方法被谁重写)，
 * 在"本体本人+被帧控制"时返回 {@code rotLerp/lerp(partialTick, 旧朝向, 当前朝向)} 的平滑值。
 * 相机绕身位置据此平滑 → 第三人称不再抖。第一人称相机不绕身、其视线仍由 ComputeCameraAngles 平滑，互不影响。</p>
 *
 * <p>双守卫(本体本人 UUID + 被帧控制)保证其他实体/正常游戏零影响；不改实体 yRot 字段本身→准星/坐标判定仍精确。</p>
 */
@Mixin(Camera.class)
public abstract class EpitaphReplayCameraMixin {

    /**
     * 拦截 Camera.setup 中 entity.getViewYRot(partialTick) 的调用，回放本体时返回平滑水平朝向。
     * 相机绕身方位据此插值 → 不抖。业务判定与计算见 {@link 回放视角平滑工具}（Mixin 只拦截+转发）。
     */
    @Redirect(
            method = "setup",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F")
    )
    private float puellamagi$smoothCameraViewYRot(Entity entity, float partialTick) {
        if (回放视角平滑工具.是否回放本体(entity)) {
            return 回放视角平滑工具.平滑视角YRot(entity, partialTick);
        }
        return entity.getViewYRot(partialTick);
    }

    /**
     * 拦截 Camera.setup 中 entity.getViewXRot(partialTick) 的调用，回放本体时返回平滑俯仰朝向。
     */
    @Redirect(
            method = "setup",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F")
    )
    private float puellamagi$smoothCameraViewXRot(Entity entity, float partialTick) {
        if (回放视角平滑工具.是否回放本体(entity)) {
            return 回放视角平滑工具.平滑视角XRot(entity, partialTick);
        }
        return entity.getViewXRot(partialTick);
    }
}
