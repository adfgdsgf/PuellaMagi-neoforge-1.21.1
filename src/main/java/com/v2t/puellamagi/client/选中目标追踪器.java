package com.v2t.puellamagi.client;

import com.v2t.puellamagi.foundation.world.交互工具;
import com.v2t.puellamagi.system.settings.玩家设置管理器;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.Optional;

/** 每帧共用一段无遮挡的准星射线。移开、切世界或关闭反馈时不保留上一个目标。 */
public final class 选中目标追踪器 {
    private 选中目标追踪器() {}

    private static 交互工具.视线 当前;

    public static void 更新(double range) {
        var mc = Minecraft.getInstance();
        var camera = mc.getCameraEntity();
        var stroke=com.v2t.puellamagi.client.input.指向输入.笔迹();
        当前 = mc.player != null && mc.level != null && camera != null
                && !com.v2t.puellamagi.client.heartseed.flow.临场塑造.绘制中()
                && 玩家设置管理器.获取布尔(mc.player,"crosshairGlow")
                ? 交互工具.指向(camera,stroke==null ? camera.getLookAngle() : stroke.终点方向(),
                        Math.max(交互工具.准星距离,range),e -> e != mc.player)
                : null;
    }

    public static Optional<交互工具.视线> 视线() { return Optional.ofNullable(当前); }

    public static boolean 是否选中(Entity entity) {
        return entity != null && 当前 != null && 当前.生物() != 0 && 当前.生物() == entity.getId();
    }

    public static void 清除() { 当前 = null; }
}
