// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/破坏诊断渲染器.java

package com.v2t.puellamagi.client.destruction;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 破坏诊断渲染器——把刀面、覆盖盒、身体中轴画进世界（客户端，纯可视化）
 *
 * 目的：让"我以为砍在脖子上"和"刀面实际落在哪"这两件事同屏可见。
 * 光看数字要在脑子里做坐标反演，看线不用。
 *
 * 颜色约定（固定，便于口头描述）：
 * - 绿线   身体中轴（脚底中心 → 眼睛点）。判定的唯一参照系。
 * - 红方框 刀面（在覆盖盒范围内截出的那一片平面）。
 * - 黄线框 切面覆盖盒（这一刀声称扫到的立体范围）。
 * - 蓝短线 刀面法线（指向保留侧），从刀面中心射出。
 *
 * 全部数值由 {@link 破坏诊断} 提供，本类只负责画（判定/计算与渲染分离）。
 */
public final class 破坏诊断渲染器 {
    private 破坏诊断渲染器() {}

    /** 法线指示线长度（格）。 */
    private static final float 法线长 = 0.5f;

    public static void 渲染(RenderLevelStageEvent event) {
        if (!破坏诊断.是否开启()) {
            return;
        }
        List<LivingEntity> 目标s = 破坏诊断.收集诊断目标();
        if (目标s.isEmpty()) {
            return;
        }

        Vec3 相机 = event.getCamera().getPosition();
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(-相机.x, -相机.y, -相机.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.lineWidth(3.0f);

        Matrix4f m = stack.last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);

        for (LivingEntity 目标 : 目标s) {
            破坏诊断.身体参照 参照 = 破坏诊断.读参照(目标);
            Vec3 脚底 = 目标.position();

            // 绿：身体中轴（脚底 → 眼睛）。存储空间竖直向上，世界里也竖直，故直接画。
            线(buffer, m, 脚底, 脚底.add(0, 参照.眼高(), 0), 0.2f, 1.0f, 0.2f, 1.0f);

            for (破坏诊断.切面事实 事实 : 破坏诊断.分析(参照)) {
                画一条切面(buffer, m, 事实, 脚底);
            }
        }

        即时网格.绘制(buffer);
        RenderSystem.enableDepthTest();
        RenderSystem.lineWidth(1.0f);
        stack.popPose();
    }

    /**
     * 画一条切面：覆盖盒线框（黄）+ 刀面截片（红）+ 法线（蓝）。
     *
     * 所有几何都存在切面自己的【存储空间】（原点=脚底、轴随存储偏航），
     * 故一律经 {@code 破坏切面.存储点转世界} 回到世界——换算只有那一处实现。
     */
    private static void 画一条切面(BufferBuilder buffer, Matrix4f m,
                                   破坏诊断.切面事实 事实, Vec3 脚底) {
        var 切面 = 事实.切面();
        AABB 盒 = 切面.本地覆盖();

        // 黄：覆盖盒 12 条棱。
        double[] xs = {盒.minX, 盒.maxX};
        double[] ys = {盒.minY, 盒.maxY};
        double[] zs = {盒.minZ, 盒.maxZ};
        for (double y : ys) {
            for (double z : zs) {
                线世界(buffer, m, 切面, new Vec3(xs[0], y, z), new Vec3(xs[1], y, z), 脚底, 1.0f, 0.85f, 0.1f, 0.7f);
            }
        }
        for (double x : xs) {
            for (double z : zs) {
                线世界(buffer, m, 切面, new Vec3(x, ys[0], z), new Vec3(x, ys[1], z), 脚底, 1.0f, 0.85f, 0.1f, 0.7f);
            }
        }
        for (double x : xs) {
            for (double y : ys) {
                线世界(buffer, m, 切面, new Vec3(x, y, zs[0]), new Vec3(x, y, zs[1]), 脚底, 1.0f, 0.85f, 0.1f, 0.7f);
            }
        }

        // 红：刀面截片。在平面内取一对正交基，以覆盖盒对角线长为半径画一个方框，
        // 再不做裁剪——它只是"这个平面的朝向和位置"的示意，画满比截准更易读。
        Vec3 n = 切面.本地平面法线();
        Vec3 中心 = 切面.本地平面点();
        Vec3 参考 = Math.abs(n.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = n.cross(参考).normalize();
        Vec3 v = n.cross(u).normalize();
        double 半径 = 盒.getSize() * 0.5;
        Vec3 a = 中心.add(u.scale(半径)).add(v.scale(半径));
        Vec3 b = 中心.add(u.scale(半径)).add(v.scale(-半径));
        Vec3 c = 中心.add(u.scale(-半径)).add(v.scale(-半径));
        Vec3 d = 中心.add(u.scale(-半径)).add(v.scale(半径));
        线世界(buffer, m, 切面, a, b, 脚底, 1.0f, 0.15f, 0.15f, 0.9f);
        线世界(buffer, m, 切面, b, c, 脚底, 1.0f, 0.15f, 0.15f, 0.9f);
        线世界(buffer, m, 切面, c, d, 脚底, 1.0f, 0.15f, 0.15f, 0.9f);
        线世界(buffer, m, 切面, d, a, 脚底, 1.0f, 0.15f, 0.15f, 0.9f);
        // 对角线：让平面朝向在任何视角下都读得出来（正对时方框会退化成一条线）。
        线世界(buffer, m, 切面, a, c, 脚底, 1.0f, 0.15f, 0.15f, 0.4f);

        // 蓝：法线（指向保留侧）。
        线世界(buffer, m, 切面, 中心, 中心.add(n.scale(法线长)), 脚底, 0.3f, 0.5f, 1.0f, 1.0f);
    }

    /** 画一条存储空间线段（内部换算到世界）。 */
    private static void 线世界(BufferBuilder buffer, Matrix4f m,
                              com.v2t.puellamagi.api.destruction.破坏切面 切面,
                              Vec3 起, Vec3 止, Vec3 脚底,
                              float r, float g, float b, float a) {
        线(buffer, m, 切面.存储点转世界(起, 脚底), 切面.存储点转世界(止, 脚底), r, g, b, a);
    }

    /** 画一条世界空间线段。 */
    private static void 线(BufferBuilder buffer, Matrix4f m, Vec3 起, Vec3 止,
                          float r, float g, float b, float a) {
        buffer.addVertex(m, (float) 起.x, (float) 起.y, (float) 起.z).setColor(r, g, b, a);
        buffer.addVertex(m, (float) 止.x, (float) 止.y, (float) 止.z).setColor(r, g, b, a);
    }
}
