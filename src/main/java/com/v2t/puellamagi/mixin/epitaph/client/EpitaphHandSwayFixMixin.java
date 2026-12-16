package com.v2t.puellamagi.mixin.epitaph.client;

import com.v2t.puellamagi.system.replay.client.回放视角平滑工具;
import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 墓志铭回放·第一人称手臂左右摆动抖动修复（I-o，渲染调用点 @Redirect，与 I-n 相机修复同源手法）。
 *
 * <p><b>根因（LivingEntity 源码铁证）</b>：第一人称手臂摆动在 {@code ItemInHandRenderer.renderHandsWithItems}
 * 里这样算——{@code (getViewYRot(pt) - lerp(yBobO, yBob)) * 0.1F}：</p>
 * <ul>
 *   <li>减号左边 {@code getViewYRot} 取自 <b>yHeadRot</b>（头朝向）：
 *       {@code return Mth.lerp(pt, this.yHeadRotO, this.yHeadRot);}</li>
 *   <li>减号右边 {@code yBob} 是<b>追随 yRot</b> 的滞后影子（LocalPlayer.aiStep 里 {@code yBob += (getYRot()-yBob)*0.5}）。</li>
 * </ul>
 * <p>正常游戏里本地玩家 {@code yHeadRot == yRot}（头=视角），两边同源、差值=真实转头惯性，手臂平滑甩动。</p>
 *
 * <p><b>回放为何抖</b>：回放本体由 {@link 实体帧数据#驱动本体精确} 精确驱动了
 * <b>yRot/yRotO</b>（准），但<b>没驱动 yHeadRot</b>（I-h 教训：硬设 yHeadRot 会打断第一人称手臂连续性，故交回 MC），
 * 而鼠标输入又被 cancel → yHeadRot 失准卡死。于是左边(死的 yHeadRot) − 右边(活的 yBob) 每 tick 跳变 → 手臂左右抖。
 * X 方向不抖，是因为 {@code getViewXRot} 取自 xRot（已被精确驱动），与 xBob 同源。</p>
 *
 * <p><b>修法（复用 I-n 已验证可靠的渲染调用点 @Redirect）</b>：拦截 renderHandsWithItems 内那一次
 * {@code getViewYRot} 调用，回放本体时返回 {@code rotLerp(pt, yRotO, yRot)}——<b>用准的 yRot 替代失准的 yHeadRot</b>。
 * 这样左边=yRot 平滑插值、右边 yBob 追的也是 yRot，差值=真实转头惯性 →
 * <b>手臂甩动效果完整保留、且相位对齐不再抖</b>。</p>
 *
 * <p><b>与"归零"方案的本质区别</b>：归零是返回 bob 值让差值=0（砍掉摆动，错）；
 * 本修法返回 yRot 插值让差值=真实惯性（保留摆动，对）。不碰 yHeadRot 字段（避开 I-h 的手复位）。</p>
 *
 * <p>双守卫（本体本人 UUID + 纯帧回放中）保证其他实体/正常游戏零影响。</p>
 */
@Mixin(ItemInHandRenderer.class)
public abstract class EpitaphHandSwayFixMixin {

    /**
     * 拦截 renderHandsWithItems 中那次 {@code getViewYRot(pt)} 调用。
     *
     * <p>回放本体时返回 {@link 回放视角平滑工具#平滑视角YRot}（用精确驱动的视角 yRot 替代失准的 yHeadRot），
     * 使手臂左右摆动差值 = 真实转头惯性、相位与 yBob 对齐 → 不抖。其余情况原样调用，零影响。
     * 业务判定与计算见 {@link 回放视角平滑工具}（Mixin 只拦截+转发，与 EpitaphReplayCameraMixin 共用）。</p>
     *
     * <p>target 写全限定签名（owner=LocalPlayer，即 renderHandsWithItems 玩家参数的静态类型）：
     * Mixin 要求 INVOKE target 必须 fully qualified。</p>
     *
     * <p>【高密度采样接入·已验证无效·已退回】曾用高密度样本把此处升级为"形状比例版"，期望还原 tick 内真实
     * 加减速曲线。实测+探针铁证：与 rotLerp 差恒在 ±1.6° 内，再经 sway 公式末尾 ×0.1 → 手臂位置差 &lt;0.2°，
     * 人眼无感。结论：第一人称手臂 sway 左边不是残余甩的真凶（真凶在 yBob 穿圈、tick 层）。
     * 高密度数据通路 M1-M3 保留为基础设施，见 可复用资产索引.md。</p>
     */
    @Redirect(
            method = "renderHandsWithItems",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getViewYRot(F)F")
    )
    private float puellamagi$smoothHandSwayViewYRot(LocalPlayer entity, float partialTick) {
        if (回放视角平滑工具.是否回放本体(entity)) {
            return 回放视角平滑工具.平滑视角YRot(entity, partialTick);
        }
        return entity.getViewYRot(partialTick);
    }
}
