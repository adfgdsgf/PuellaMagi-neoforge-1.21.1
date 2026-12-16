// 文件路径: src/main/java/com/v2t/puellamagi/system/replay/client/回放视角平滑工具.java

package com.v2t.puellamagi.system.replay.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * 回放视角平滑工具 —— 回放本体"渲染层视角插值"的统一业务处理器。
 *
 * <h2>为什么存在</h2>
 * 墓志铭本体纯帧回放期，本体的 {@code yRot/xRot} 被 {@code 实体帧数据.驱动本体精确} 每 tick 精确设为帧目标，
 * 但原版 {@code getViewYRot/getViewXRot} 对"本地控制实体"<b>不插值</b>（直接返回当前帧终点）。
 * 凡读这对方法定位"看的方向"的渲染逻辑（第三人称相机绕身、第一人称手臂 sway）都会拿到每 tick 跳变的朝向 → 抖。
 *
 * <p>修法统一为：在那些渲染调用点 {@code @Redirect} 拦截，回放本体时返回
 * {@code rotLerp/lerp(partialTick, 旧朝向, 当前朝向)} 的平滑值（用精确驱动的 yRot/xRot，不碰 yHeadRot）。</p>
 *
 * <h2>本类职责（消除两个 Mixin 的重复）</h2>
 * {@link com.v2t.puellamagi.mixin.epitaph.client.EpitaphReplayCameraMixin}（第三人称相机）与
 * {@link com.v2t.puellamagi.mixin.epitaph.client.EpitaphHandSwayFixMixin}（第一人称手臂 sway）
 * 曾各自重复"是否回放本体"判定 + "rotLerp 视角平滑"两段逻辑。抽到此处后，两个 Mixin <b>只做拦截+转发</b>，
 * 业务判定与计算集中在本类（高内聚、低耦合，符合"Mixin 不写业务"原则）。
 *
 * <p>纯客户端渲染工具，不持状态。</p>
 */
public final class 回放视角平滑工具 {

    private 回放视角平滑工具() {}

    /**
     * 判定：传入实体是否为"正被帧控制的回放本体本人"。
     *
     * <p>双守卫（本体本人 UUID + 纯帧回放中）保证其他实体/正常游戏零影响。</p>
     *
     * @param entity 渲染调用点正在处理的实体（相机/第一人称手臂场景下恒为本地玩家本体）
     * @return true 表示当前处于本体纯帧回放、需接管视角平滑
     */
    public static boolean 是否回放本体(Entity entity) {
        LocalPlayer 本体 = Minecraft.getInstance().player;
        if (本体 == null || entity != 本体) {
            return false;
        }
        return 客户端复刻管理器.本体是否纯帧回放中(本体.getUUID());
    }

    /**
     * 回放本体的水平视角（yRot）平滑值。
     *
     * <p>{@code rotLerp} 自带 wrapDegrees，正确处理 ±180 环绕。用精确驱动的 yRot/yRotO，
     * 不读失准的 yHeadRot（避开 I-h"硬设头朝向破坏第一人称连续性"的教训）。</p>
     */
    public static float 平滑视角YRot(Entity entity, float partialTick) {
        return Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
    }

    /**
     * 回放本体的俯仰视角（xRot）平滑值。
     *
     * <p>pitch 范围 -90~90 不环绕，用线性 {@code lerp} 即可，与原版 {@code getViewXRot} 一致。</p>
     */
    public static float 平滑视角XRot(Entity entity, float partialTick) {
        return Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
    }
}
