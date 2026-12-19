package com.v2t.puellamagi.client.gui.hud;

import com.v2t.puellamagi.foundation.client.ui.界面字体;
import com.v2t.puellamagi.foundation.client.hud.世界锚定HUD基类;
import com.mojang.blaze3d.systems.RenderSystem;
import com.v2t.puellamagi.client.客户端队伍缓存;
import com.v2t.puellamagi.foundation.client.ui.GUI玩家头像;
import com.v2t.puellamagi.client.team.队友位置解算;
import com.v2t.puellamagi.system.settings.玩家设置管理器;
import com.v2t.puellamagi.foundation.math.数学工具;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 队友头像HUD
 *
 * <h2>显示规则</h2>
 * <ul>
 *     <li>渲染范围内 + 无实心方块遮挡 → 不显示（能直接看到玩家模型）</li>
 *     <li>渲染范围内 + 被实心方块遮挡 → 显示（模型被挡住）</li>
 *     <li>渲染范围外 → 始终显示</li>
 *     <li>视野外 → 钉在屏幕边缘</li>
 *     <li>跨维度/离线 → 不显示</li>
 * </ul>
 *
 * <h2>骨架复用</h2>
 * 投影 / 维度过滤 / 按距离缩放 / 视野外钉边缘 / 逐项绘制调度等"世界锚定 HUD"通用流程，
 * 全部继承 {@link 世界锚定HUD基类}（模板方法）。本类只填差异点：数据源、跳过自己 + 遮挡可见性
 * 过滤、头顶偏移、尺度=头像像素边长、画头像 + 距离文字 + 透明度。
 *
 * <h2>数据来源</h2>
 * 由 {@link 队友位置解算} 每帧算出的连续位置，而非同步包的离散点——服务端按 tick 间隔同步，
 * 直接拿来画会"每收一个包跳一次"。解算内部对近处队友走实体原版插值、远处走同步点平滑逼近，
 * 本 HUD 只管画，不关心同步频率（频率变了无需改这里）。
 */
public class 队友头像HUD extends 世界锚定HUD基类<队友位置解算.位置> {

    public static final 队友头像HUD INSTANCE = new 队友头像HUD();

    // ==================== 距离阈值（用于尺寸 / 透明度分段）====================

    private static final double 近距离 = 16.0;
    private static final double 远距离 = 64.0;
    private static final double 极远距离 = 256.0;
    private static final double 超远距离 = 512.0;

    // ==================== 尺寸（尺度语义=头像像素边长）====================

    private static final float 最大尺寸 = 5f;
    private static final float 基础尺寸 = 3f;
    private static final float 最小尺寸 = 2f;
    private static final float 边缘尺寸 = 4f;

    /**
     * 头像绘制基准边长：先按此边长绘制、再用矩阵缩放到目标尺寸。
     *
     * <p>取 8 = 皮肤纹理头部区域的原始 UV 边长（8×8），此时 blit 是 1:1 采样、无缩放损失，
     * 再由矩阵统一缩放，画质优于"直接按 2~5 的小整数 blit"（后者硬缩采样会糊）。</p>
     */
    private static final int 头像基准边长 = 8;

    // ==================== 透明度 ====================

    private static final float 近距离透明度 = 0.7f;
    private static final float 正常透明度 = 1.0f;
    private static final float 远距离最低透明度 = 0.5f;
    private static final float 超远最低透明度 = 0.2f;

    // ==================== 头顶偏移 ====================

    private static final double 头顶偏移 = 1.5;

    // ==================== 高亮 ====================

    private static final int 高亮边框色 = 0xFFFFD700;

    private 队友头像HUD() {}

    // ==================== 启用 / 数据源 ====================

    @Override
    protected boolean 是否启用(Minecraft mc) {
        if (!客户端队伍缓存.有队伍()) return false;
        // 显示开关已迁入玩家个人设置（与队伍解耦），读本地玩家设置镜像
        return 玩家设置管理器.获取布尔(mc.player, "showTeammateAvatar");
    }

    /**
     * 数据源 = 每帧解算出的连续位置（而非同步包的离散点），故需要基类下发的 partialTick。
     */
    @Override
    protected Iterable<? extends 队友位置解算.位置> 获取数据源(float partialTick) {
        return 队友位置解算.解算全部(Minecraft.getInstance(),
                客户端队伍缓存.获取所有队友位置(),
                partialTick);
    }

    // ==================== 条目字段映射 ====================

    @Override
    protected ResourceLocation 获取维度(队友位置解算.位置 项) {
        return 项.维度();
    }

    @Override
    protected double 获取世界X(队友位置解算.位置 项) {
        return 项.x();
    }

    @Override
    protected double 获取世界Y(队友位置解算.位置 项) {
        return 项.y();
    }

    @Override
    protected double 获取世界Z(队友位置解算.位置 项) {
        return 项.z();
    }

    // ==================== 过滤 / 钩子 ====================

    /**
     * 跳过自己 + 遮挡可见性：能直接看到模型（在渲染范围内且无实心方块遮挡）时不显示头像，
     * 被墙挡住或在渲染范围外才显示。
     */
    @Override
    protected boolean 通过过滤(Minecraft mc, 队友位置解算.位置 项, double 距离) {
        if (项.uuid().equals(mc.player.getUUID())) return false;

        double 渲染距离格 = mc.options.renderDistance().get() * 16.0;
        boolean 在渲染范围内 = 距离 <= 渲染距离格;
        boolean 模型可见 = 在渲染范围内 && 队友模型可见(mc, 项);

        // 能看见模型 → 不显示头像；看不见（被挡/超距）才显示
        return !模型可见;
    }

    @Override
    protected double 获取头顶偏移() {
        return 头顶偏移;
    }

    /** 视野外钉到屏幕边缘 */
    @Override
    protected boolean 是否钉边缘() {
        return true;
    }

    /**
     * 尺度语义 = 头像像素边长：边缘项用固定边缘尺寸；否则按距离近大远小分段。
     * 复用 {@link 数学工具#距离分段映射}（近/中/远三段线性），不再各自重写分段。
     */
    @Override
    protected float 计算尺度(double 距离, boolean 在边缘) {
        if (在边缘) return 边缘尺寸;
        return 数学工具.距离分段映射(距离,
                近距离, 远距离, 极远距离,
                最大尺寸, 基础尺寸, 最小尺寸);
    }

    // ==================== 可见性判断 ====================

    /**
     * 判断队友模型是否可见（无实心方块遮挡）：从摄像机眼睛位置向队友位置做射线检测，
     * 只检测遮挡视线的方块（花、火把、玻璃等不算遮挡）。
     */
    private boolean 队友模型可见(Minecraft mc, 队友位置解算.位置 pos) {
        Vec3 cameraPos = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 targetPos = new Vec3(pos.x(), pos.y(), pos.z());

        BlockHitResult hitResult = mc.level.clip(new ClipContext(
                cameraPos,
                targetPos,
                ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE,
                mc.player
        ));

        // 射线没命中任何方块 → 可见
        if (hitResult.getType() == HitResult.Type.MISS) {
            return true;
        }

        // 命中方块：命中点在队友之后才算可见（之前=被挡）
        double hitDist = hitResult.getLocation().distanceTo(cameraPos);
        double targetDist = targetPos.distanceTo(cameraPos);
        return hitDist >= targetDist;
    }

    // ==================== 透明度（队友 HUD 特有）====================

    private float 计算透明度(double distance) {
        if (distance <= 近距离) {
            return 近距离透明度;
        } else if (distance <= 远距离) {
            return 正常透明度;
        } else if (distance <= 极远距离) {
            float t = (float) ((distance - 远距离) / (极远距离 - 远距离));
            return 正常透明度 + (远距离最低透明度 - 正常透明度) * t;
        } else if (distance <= 超远距离) {
            float t = (float) ((distance - 极远距离) / (超远距离 - 极远距离));
            return 远距离最低透明度 + (超远最低透明度 - 远距离最低透明度) * t;
        } else {
            return 超远最低透明度;
        }
    }

    // ==================== 绘制 ====================

    @Override
    protected void 绘制(GuiGraphics graphics, Minecraft mc, 锚定项<队友位置解算.位置> 项) {
        // 保留浮点尺寸，利用矩阵缩放做无损放大（不 round 成整数，避免糊化与抖动）
        float size = 项.尺度;
        float alpha = 计算透明度(项.距离);

        UUID uuid = 项.数据.uuid();
        boolean 高亮 = 客户端队伍缓存.是否高亮(uuid);
        绘制队友标记(graphics, uuid, 项.屏幕X(), 项.屏幕Y(), size, alpha, 高亮, 项.距离);
    }

    /**
     * 绘制单个队友标记。布局：[头像][距离m]，距离在头像右侧、垂直居中。
     *
     * <h2>为何头像走矩阵缩放而非整数 blit</h2>
     * 缩小一倍后尺寸只有 2~5 像素，若像原先那样把浮点尺度 {@code round} 成整数再 blit，
     * 相邻档位间只差 1 像素 → 走动时尺寸整格跳变（看着一抖一抖），且小整数下皮肤 8×8 头部
     * 被硬缩采样会糊。改为保留浮点尺寸、用 {@code PoseStack.scale} 缩放绘制：
     * 缩放由 GPU 双线性采样完成，尺寸连续变化、边缘清晰。
     *
     * <h2>为何边框单独在屏幕坐标系画</h2>
     * 边框是 {@code fill} 出来的 1 像素实色矩形，若一并进缩放矩阵，1px 会被缩成 0.x px，
     * 在小尺寸下边框比头像本体还抢眼甚至盖住头像。故头像进缩放、边框留在屏幕坐标系恒为 1px。
     *
     * @param centerX 浮点屏幕中心 X（头像几何中心）
     * @param centerY 浮点屏幕中心 Y
     * @param size    浮点头像边长（像素），允许小数以支持平滑缩放
     */
    private void 绘制队友标记(GuiGraphics graphics, UUID uuid, float centerX, float centerY,
                              float size, float alpha, boolean 高亮, double distance) {
        Minecraft mc = Minecraft.getInstance();

        // ---- 边框：屏幕坐标系恒 1 像素，包住头像外沿 ----
        int 左 = Math.round(centerX - size / 2f);
        int 上 = Math.round(centerY - size / 2f);
        int 右 = Math.round(centerX + size / 2f);
        int 下 = Math.round(centerY + size / 2f);

        int borderAlpha = (int) (alpha * (高亮 ? 255 : 180)) << 24;
        int borderColor = 高亮
                ? ((高亮边框色 & 0x00FFFFFF) | borderAlpha)
                : borderAlpha;
        graphics.fill(左 - 1, 上 - 1, 右 + 1, 下 + 1, borderColor);

        // ---- 头像：矩阵缩放绘制，尺寸连续、边缘清晰 ----
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);

        graphics.pose().pushPose();
        // 先平移到中心再缩放：保证缩放围绕头像中心而非屏幕原点
        graphics.pose().translate(centerX, centerY, 0);
        float 缩放 = size / 头像基准边长;
        graphics.pose().scale(缩放, 缩放, 1f);
        // 缩放坐标系内以 (0,0) 为几何中心画基准边长的头像
        int 半边 = 头像基准边长 / 2;
        GUI玩家头像.绘制(graphics, uuid, -半边, -半边, 头像基准边长);
        graphics.pose().popPose();

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();

        // ---- 距离文字：屏幕坐标系，头像右侧垂直居中 ----
        String distText = Math.round(distance) + "m";
        int textX = 右 + 2;
        int textY = Math.round(centerY - 界面字体.获取().lineHeight / 2f);

        int textAlpha = (int) (alpha * 255);
        int textColor = (textAlpha << 24) | 0xCCCCCC;

        graphics.drawString(界面字体.获取(), distText, textX, textY, textColor, true);
    }
}
