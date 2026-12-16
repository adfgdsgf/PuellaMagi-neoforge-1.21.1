// 文件路径: src/main/java/com/v2t/puellamagi/client/选中目标追踪器.java

package com.v2t.puellamagi.client;

import com.v2t.puellamagi.system.settings.玩家设置管理器;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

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

    /** 选中拾取的最大距离（方块），与灾厄标记技能射线一致，保证"看得到光=标得到" */
    private static final double 拾取距离 = 32.0;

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

        LivingEntity 命中 = 射线拾取生物(mc, 拾取距离);
        选中实体ID = (命中 != null) ? 命中.getId() : -1;
    }

    /**
     * 沿摄像机视线做实体射线拾取，返回命中的第一个生物（排除自己）；无命中返回 null。
     * 每帧实时计算，准星移开即返回 null，从根本上杜绝残留发光。
     */
    private static LivingEntity 射线拾取生物(Minecraft mc, double 距离) {
        Entity 视点 = mc.getCameraEntity();
        if (视点 == null) return null;

        Vec3 起点 = 视点.getEyePosition(1.0f);
        Vec3 视向 = 视点.getViewVector(1.0f);
        Vec3 终点 = 起点.add(视向.x * 距离, 视向.y * 距离, 视向.z * 距离);

        AABB 搜索框 = 视点.getBoundingBox()
                .expandTowards(视向.scale(距离))
                .inflate(1.0);

        Predicate<Entity> 可选 = e ->
                e instanceof LivingEntity
                        && !e.equals(mc.player)
                        && e.isPickable()
                        && !e.isSpectator();

        EntityHitResult 命中 = net.minecraft.world.entity.projectile.ProjectileUtil
                .getEntityHitResult(视点, 起点, 终点, 搜索框, 可选, 距离 * 距离);

        if (命中 != null && 命中.getEntity() instanceof LivingEntity 生物) {
            return 生物;
        }
        return null;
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
