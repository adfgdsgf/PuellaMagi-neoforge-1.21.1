// 文件路径: src/main/java/com/v2t/puellamagi/client/选中目标追踪器.java

package com.v2t.puellamagi.client;

import com.v2t.puellamagi.system.settings.玩家设置管理器;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import com.v2t.puellamagi.foundation.world.交互工具;

/**
 * 选中目标追踪器（纯客户端 · 准星指向反馈的数据源）
 *
 * <h2>职责</h2>
 * 每渲染帧记录"准星此刻指着的实体"的 id，作为"选定目标类技能"（如灾厄标记）的<b>选中反馈</b>
 * 数据源。渲染管线（{@code CrosshairGlowMixin}）读它决定给谁描发光轮廓。
 *
 * <h2>为何自己做射线拾取（不用 mc.crosshairPickEntity）</h2>
 * {@code mc.crosshairPickEntity} 在准星移开实体后<b>不会清空</b>，会残留上次命中的实体，
 * 导致"对准过一次再移开仍发光"的 bug。故本类每帧自己沿视线做实体射线拾取，
 * 移开即命中为空、立即清选中，保证"只在准星实时指向时才发光"。
 *
 * <h2>为何只记 id 而非实体引用</h2>
 * 发光判定发生在实体自己的渲染流程里，用 id 比对最直接，也避免持有引用导致的跨帧失效。
 *
 * <h2>开关</h2>
 * 受个人设置 {@code crosshairGlow} 控制：关闭时清空选中。纯客户端、纯表现。
 */
public final class 选中目标追踪器 {

    private 选中目标追踪器() {}

    /** 当前准星指向的实体 id；-1 表示无选中 */
    private static int 选中实体ID = -1;

    /**
     * 每渲染帧更新：自己做射线拾取取准星指向的生物。挂在客户端渲染 tick。
     */
    public static void 更新() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            选中实体ID = -1;
            return;
        }
        // 开关关闭 → 不选中任何目标
        if (!玩家设置管理器.获取布尔(mc.player, "crosshairGlow")) {
            选中实体ID = -1;
            return;
        }

        LivingEntity 命中 = 交互工具.获取准星指向生物(mc.getCameraEntity(), 交互工具.准星距离, e -> e != mc.player);
        选中实体ID = (命中 != null) ? 命中.getId() : -1;
    }

    /**
     * 判断某实体是否为当前选中目标（供渲染管线调用）
     */
    public static boolean 是否选中(Entity entity) {
        return entity != null && 选中实体ID != -1 && entity.getId() == 选中实体ID;
    }

    /**
     * 客户端断开时清理
     */
    public static void 清除() {
        选中实体ID = -1;
    }
}
