// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/身体地图渲染器.java

package com.v2t.puellamagi.client.destruction;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * 身体地图渲染器——把每个区域的盒子按角色上色画进世界（客户端，纯可视化）
 *
 * 一眼看见"系统眼里的这具身体长什么样"：哪块是撑地的、哪块是主体、哪块是突出物。
 *
 * 只画【最近一只】：同屏画多只会糊成一团线，而验证角色推导一次看一只就够
 * （HUD 也是只列最近一只，两者口径一致）。
 *
 * 颜色约定（固定，便于口头描述）：
 * - 蓝  支撑（撑地的部分）
 * - 白  主体（体积最大）
 * - 橙  末端（突出于邻居之外的突出物）
 * - 紫  中间
 *
 * 数据全部来自 {@link 身体地图}，本类只负责画（计算与渲染分离）。
 */
public final class 身体地图渲染器 {
    private 身体地图渲染器() {}

    public static void 渲染(RenderLevelStageEvent event) {
        if (!破坏诊断.是否开启()) {
            return;
        }
        LivingEntity 目标 = 最近目标();
        if (目标 == null) {
            return;
        }
        身体地图.地图 地图 = 身体地图.获取(目标.getId());
        if (地图 == null) {
            return;
        }

        Vec3 相机 = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(-相机.x, -相机.y, -相机.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.lineWidth(2.0f);

        Matrix4f m = stack.last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);

        for (身体地图.区域 区 : 地图.区域s()) {
            float[] c = 角色配色(地图.取角色(区.部件名()));
            画盒(buffer, m, 区.盒(), 目标, partialTick, c[0], c[1], c[2], c[3]);
        }

        即时网格.绘制(buffer);
        RenderSystem.enableDepthTest();
        RenderSystem.lineWidth(1.0f);
        stack.popPose();
    }

    /** 附近最近的有地图的生物（与 HUD 同一口径：只看一只）。 */
    private static LivingEntity 最近目标() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return null;
        }
        LivingEntity 最近 = null;
        double 最近距离 = Double.MAX_VALUE;
        for (LivingEntity 生物 : 破坏诊断.收集地图目标()) {
            double d = 生物.distanceToSqr(mc.player);
            if (d < 最近距离) {
                最近距离 = d;
                最近 = 生物;
            }
        }
        return 最近;
    }

    /** 角色 → RGBA。 */
    private static float[] 角色配色(身体地图.角色 角) {
        switch (角) {
            case 支撑: return new float[]{0.25f, 0.55f, 1.0f, 0.85f};   // 蓝
            case 主体: return new float[]{1.0f, 1.0f, 1.0f, 0.75f};     // 白
            case 末端: return new float[]{1.0f, 0.55f, 0.1f, 0.9f};     // 橙
            default:   return new float[]{0.75f, 0.35f, 1.0f, 0.6f};    // 紫
        }
    }

    /** 画一个脚底空间的盒（12 条棱，逐点换算到世界）。 */
    private static void 画盒(BufferBuilder buffer, Matrix4f m, AABB 盒,
                            LivingEntity 实体, float partialTick,
                            float r, float g, float b, float a) {
        double[] xs = {盒.minX, 盒.maxX};
        double[] ys = {盒.minY, 盒.maxY};
        double[] zs = {盒.minZ, 盒.maxZ};
        for (double y : ys) {
            for (double z : zs) {
                线(buffer, m, new Vec3(xs[0], y, z), new Vec3(xs[1], y, z), 实体, partialTick, r, g, b, a);
            }
        }
        for (double x : xs) {
            for (double z : zs) {
                线(buffer, m, new Vec3(x, ys[0], z), new Vec3(x, ys[1], z), 实体, partialTick, r, g, b, a);
            }
        }
        for (double x : xs) {
            for (double y : ys) {
                线(buffer, m, new Vec3(x, y, zs[0]), new Vec3(x, y, zs[1]), 实体, partialTick, r, g, b, a);
            }
        }
    }

    private static void 线(BufferBuilder buffer, Matrix4f m, Vec3 起, Vec3 止,
                          LivingEntity 实体, float partialTick,
                          float r, float g, float b, float a) {
        Vec3 w起 = 身体地图.部件点转世界(起, 实体, partialTick);
        Vec3 w止 = 身体地图.部件点转世界(止, 实体, partialTick);
        buffer.addVertex(m, (float) w起.x, (float) w起.y, (float) w起.z).setColor(r, g, b, a);
        buffer.addVertex(m, (float) w止.x, (float) w止.y, (float) w止.z).setColor(r, g, b, a);
    }
}
