package com.v2t.puellamagi.client.input.gesture;

import com.v2t.puellamagi.client.input.指向输入;
import com.v2t.puellamagi.core.config.客户端配置;
import com.v2t.puellamagi.core.config.客户端配置.甩动视角;
import com.v2t.puellamagi.foundation.client.render.跟随取景;
import com.v2t.puellamagi.foundation.input.指向移动;
import com.v2t.puellamagi.常量;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** 只在实际起摆后持有镜头。原版负责第三人称的遮挡裁剪，切换视角时立即让出控制。 */
@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public final class 甩动镜头 {
    private static final double 转速 = 80, 留白 = .15, 自由区 = .35, 过渡秒 = .35;
    // 在预判时窗内完成约 95% 的拉远，当前画幅需求仍是硬下界。
    private static final double 响应 = -Math.log(.05) / 过渡秒;
    private static final double 刻长 = 1.0 / SharedConstants.TICKS_PER_SECOND;
    private static 甩动镜头 当前;
    private static double 视场角;
    private static float 默认后距;
    private final LocalPlayer 玩家;
    private final CameraType 原视角;
    private CameraType 已设视角;
    private long 上帧 = Util.getNanos();
    private double 拉远, 回收进度;

    private 甩动镜头(LocalPlayer player, CameraType type) {
        玩家 = player;
        原视角 = 已设视角 = type;
    }

    @SubscribeEvent
    public static void 采集视场角(ViewportEvent.ComputeFov event) {
        if (event.usedConfiguredFov() && event.getCamera() == Minecraft.getInstance().gameRenderer.getMainCamera())
            视场角 = event.getFOV();
    }

    @SubscribeEvent
    public static void 后退(CalculateDetachedCameraDistanceEvent event) {
        if (event.isCameraFlipped() || event.getCamera() != Minecraft.getInstance().gameRenderer.getMainCamera()) return;
        float scale = event.getEntityScalingFactor();
        if (scale <= 0) return;
        默认后距 = event.getDistance() * scale;
        if (当前 != null && event.getCamera().getEntity() == 当前.玩家)
            event.setDistance((float) (当前.距离() / scale));
    }

    public static void 更新(float partial) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        var type = mc.options.getCameraType();
        if (当前 != null && type != 当前.已设视角) {
            // 玩家主动 F5 或其他运镜接管，不能随后再把镜头切回来。
            当前 = null;
            指向输入.放弃跟拍();
            return;
        }
        if (p == null || mc.getCameraEntity() != p || type.isMirrored() || p.isScoping()
                || p.isSleeping() || !p.isAlive() || p.isSpectator() || mc.screen != null
                || mc.getOverlay() != null || mc.isPaused() || !mc.isWindowActive()
                || 当前 != null && 当前.玩家 != p) {
            结束(mc);
            return;
        }
        var mode = 客户端配置.甩动镜头.get();
        if (mode != 甩动视角.PULL_BACK) {
            if (当前 != null) 结束(mc);
            return;
        }
        var target = 指向输入.跟拍目标(p);
        if (target != null && target.isAlive() && target != p) {
            if (当前 == null) 当前 = new 甩动镜头(p, type);
            当前.跟随(mc, target, partial);
        } else if (当前 != null) {
            当前.恢复(mc);
        }
    }

    private static void 结束(Minecraft mc) {
        if (当前 != null) mc.options.setCameraType(当前.原视角);
        当前 = null;
        指向输入.放弃跟拍();
    }

    private double 间隔() {
        long now = Util.getNanos();
        double dt = (now - 上帧) / 1e9;
        上帧 = now;
        return Math.clamp(dt, 0, 刻长);
    }

    private double 基距() { return 原视角.isFirstPerson() ? 0 : 默认后距; }

    private double 距离() {
        double t = 回收进度;
        return 基距() + 拉远 * (1 - t * t * (3 - 2 * t));
    }

    private void 跟随(Minecraft mc, Entity target, float partial) {
        var window = mc.getWindow();
        double aspect = (double) window.getWidth() / Math.max(1, window.getHeight());
        var view = 跟随取景.创建(视场角 > 0 ? 视场角 : mc.options.fov().get(), aspect, 留白, 自由区);
        var box = target.getBoundingBox();
        var center = target.getPosition(partial).add(box.getCenter().subtract(target.position()));
        var offset = center.subtract(玩家.getEyePosition(partial));
        float yaw = 玩家.getYRot(), pitch = 玩家.getXRot();
        double dt = 间隔();
        var half = new Vec3(box.getXsize(), box.getYsize(), box.getZsize()).scale(.5);
        var camera = mc.gameRenderer.getMainCamera();
        double actual = 已设视角.isFirstPerson() ? 0 : camera.getPosition().distanceTo(玩家.getEyePosition(camera.getPartialTickTime()));
        转向(view.跟随(offset, new 跟随取景.视轴(yaw, pitch), 转速 * dt, actual));
        var axes = new 跟随取景.视轴(玩家.getYRot(), 玩家.getXRot());
        // 使用与渲染相同的相对位移预测，避免把玩家与目标共同的平移算成甩动。
        var delta = 位移(target).subtract(位移(玩家));
        var ahead = 跟随取景.预判(offset, delta.scale(过渡秒 / 刻长));
        double now = view.退距(axes, offset, half);
        double future = view.退距(axes, ahead, half);
        double distance = 距离();
        // 同一次甩动只拉远不推近，防止每转一圈镜头往复伸缩。
        double wanted = Math.max(now, distance + Math.max(0, future - distance) * -Math.expm1(-dt * 响应));
        拉远 = wanted - 基距();
        回收进度 = 0;
        if (已设视角.isFirstPerson() && 拉远 >= 玩家.getBbWidth()) {
            已设视角 = CameraType.THIRD_PERSON_BACK;
            mc.options.setCameraType(已设视角);
        }
    }

    private void 转向(跟随取景.转角 turn) {
        if (turn.偏航() != 0 || turn.俯仰() != 0)
            玩家.turn(turn.偏航() / 指向移动.单位角度, turn.俯仰() / 指向移动.单位角度);
    }

    private static Vec3 位移(Entity e) { return e.position().subtract(e.getPosition(0)); }

    private void 恢复(Minecraft mc) {
        回收进度 = Math.min(1, 回收进度 + 间隔() / 过渡秒);
        if (回收进度 >= 1 || 拉远 == 0 || 原视角.isFirstPerson() && 距离() < 玩家.getBbWidth()) 结束(mc);
    }
}
