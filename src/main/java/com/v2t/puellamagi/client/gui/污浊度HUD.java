// 文件路径: src/main/java/com/v2t/puellamagi/client/gui/污浊度HUD.java

package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.foundation.client.ui.界面字体;
import com.v2t.puellamagi.system.resource.impl.污浊度资源;
import com.v2t.puellamagi.system.series.impl.灵魂宝石系列;
import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.foundation.client.hud.HUD布局数据;
import com.v2t.puellamagi.foundation.client.hud.I可编辑HUD;
import com.v2t.puellamagi.client.soulgem.灵魂宝石外观;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.foundation.data.本地化工具;
import com.v2t.puellamagi.foundation.client.render.渲染工具;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * 污浊度HUD覆盖层
 *
 * 显示灵魂宝石系玩家的污浊度状态
 * 支持：位置编辑、方向切换、缩放调整
 */
public class 污浊度HUD implements LayeredDraw.Layer, I可编辑HUD {

    public static final 污浊度HUD INSTANCE = new 污浊度HUD();

    // HUD标识
    private static final String HUD_ID = "corruption";

    // 基础尺寸（未缩放）
    private static final int 基础宽度 = 144;
    private static final int 基础高度 = 20;

    // 原图坐标统一定义。裁掉上下透明留白，横竖向复用相同的镶嵌孔与进度窗口。
    private static final ResourceLocation 外框 = 资源工具.纹理("gui/soul_gem/meter");
    private static final int 原宽 = 2172, 原高 = 724;
    private static final int 裁剪左 = 46, 裁剪上 = 212, 仪表宽 = 2080, 仪表高 = 290;
    private static final int 托心X = 212, 托心Y = 352, 宝石尺寸 = 246;
    private static final int 窗口左 = 325, 窗口右 = 2041, 窗口顶 = 309, 窗口底 = 405;
    private static final int 默认X = 5;
    private static final int 默认Y = 5;

    // 颜色定义
    private static final int 颜色_纯净 = 0xFF8844FF;
    private static final int 颜色_中等 = 0xFF4422AA;
    private static final int 颜色_污浊 = 0xFF111111;
    private static final int 颜色_槽底 = 0xFF100C1B;
    private static final int 颜色_文字 = 0xFFFFFFFF;
    private static final int 颜色_文字阴影 = 0xFF000000;

    // 布局数据
    private final HUD布局数据 布局 = new HUD布局数据(HUD_ID, 默认X, 默认Y,
            true,  // 支持方向
            true,  // 支持缩放
            0.5f, 2.0f  // 缩放范围
    );

    // 动画相关
    private float 显示进度动画 = 0f;
    // 污浊度数值的平滑追逐：回放开始/结束瞬间贴合（不播 20→2 追赶动画），其余时候正常渐变。
    private final com.v2t.puellamagi.foundation.math.平滑追逐值 当前显示值 = new com.v2t.puellamagi.foundation.math.平滑追逐值(0f);
    private static final float 动画速度 = 0.1f;
    private long 淡出开始时间 = 0;
    private static final long 防抖时间_毫秒 = 500;

    // 编辑模式
    private boolean 编辑模式 = false;

    // 当前渲染位置（用于坐标检测）
    private int 渲染X, 渲染Y, 渲染宽度, 渲染高度;

    private 污浊度HUD() {}

    //==================== LayeredDraw.Layer 实现 ====================

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;

        if (player == null) return;
        if (mc.options.hideGui && !编辑模式) return;

        // 原始判断
        boolean 原始应显示 = 编辑模式 || 是否显示污浊度(player);

        // 防抖逻辑：一旦开始淡出，短时间内忽略"显示"请求
        boolean shouldShow;
        if (!原始应显示) {
            // 开始淡出
            if (淡出开始时间 == 0) {
                淡出开始时间 = System.currentTimeMillis();
            }
            shouldShow = false;
        } else {
            // 原始判断为"显示"，检查是否在防抖期内
            if (淡出开始时间 > 0 && System.currentTimeMillis() - 淡出开始时间 < 防抖时间_毫秒) {
                // 防抖期内，继续隐藏
                shouldShow = false;
            } else {
                // 正常显示
                淡出开始时间 = 0;
                shouldShow = true;
            }
        }

        if (!shouldShow) {
            显示进度动画 = 渲染工具.动画插值(显示进度动画, 0f, 动画速度);
            if (显示进度动画 < 0.01f) {
                淡出开始时间 = 0;  // 完全隐藏后重置
                return;
            }
        } else {
            显示进度动画 = 渲染工具.动画插值(显示进度动画, 1f, 动画速度);
        }

        // 获取污浊度百分比
        if (shouldShow) {
            float 目标值 = 污浊度资源.当前百分比(player);
            // 传入"贴合世代号"：仅回放开始数据到位、回放结束恢复时世代变 → 那一帧贴合不渐变；
            //   回放中途录制的剧变(2→20) 与 平时游戏 世代不变 → 正常平滑。见 平滑追逐值 注释。
            int 贴合世代 = 客户端复刻管理器.获取贴合世代();
            当前显示值.更新(目标值, 动画速度, 贴合世代);
        }

        // 计算实际尺寸和位置
        boolean horizontal = 布局.获取方向() == HUD方向.横向;

        int[] size = 获取尺寸();
        渲染宽度 = size[0];
        渲染高度 = size[1];
        int[] 位置 = 布局.限制在屏幕内(布局.获取X(), 布局.获取Y(), 渲染宽度, 渲染高度);
        渲染X = 位置[0];
        渲染Y = 位置[1];

        float alpha = 显示进度动画;

        // 绘制污浊度条
        绘制污浊度条(graphics, 界面字体.获取(), player, 渲染X, 渲染Y, 渲染宽度, 渲染高度,
                当前显示值.获取当前值(), alpha, horizontal);

        // 编辑模式边框
        if (编辑模式) {
            绘制编辑边框(graphics, false);
        }
    }

    private boolean 是否显示污浊度(Player player) {
        return 契约管理器.是否已契约(player) && 灵魂宝石系列.是否属于(player);
    }

    private void 绘制污浊度条(GuiGraphics g, Font font, Player player, int x, int y,
                           int width, int height, float percent, float alpha, boolean horizontal) {
        if (alpha < 0.01f) return;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        if (!horizontal) {
            pose.translate(0, height, 0);
            pose.mulPose(Axis.ZN.rotationDegrees(90));
        }
        pose.scale((horizontal ? width : height) / (float) 仪表宽,
                (horizontal ? height : width) / (float) 仪表高, 1);
        pose.translate(-裁剪左, -裁剪上, 0);
        float value = Math.clamp(percent, 0f, 1f);
        绘制进度(g, value, alpha);
        g.fill(165, 285, 259, 416, 渲染工具.调整透明度(颜色_槽底, alpha));
        RenderSystem.enableBlend();
        try {
            g.setColor(1, 1, 1, alpha);
            g.blit(外框, 裁剪左, 裁剪上, 裁剪左, 裁剪上, 仪表宽, 仪表高, 原宽, 原高);
            g.setColor(1, 1, 1, 1);
            pose.pushPose();
            pose.translate(托心X, 托心Y, 0);
            if (!horizontal) pose.mulPose(Axis.ZP.rotationDegrees(90));
            g.blit(-宝石尺寸 / 2, -宝石尺寸 / 2, 0, 宝石尺寸, 宝石尺寸,
                    灵魂宝石外观.仪表图标(player), 1, 1, 1, alpha);
            pose.popPose();
        } finally {
            g.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
        // 竖向仪表保留从下向上的填充方向，文字仍正向显示。
        pose.translate((窗口左 + 窗口右) / 2f, (窗口顶 + 窗口底) / 2f, 0);
        if (!horizontal) pose.mulPose(Axis.ZP.rotationDegrees(90));
        String text = Math.round(value * 100) + "%";
        float textScale = Math.min(12f, (horizontal ? 窗口右 - 窗口左 : 仪表高) / (float) font.width(text));
        pose.scale(textScale, textScale, 1);
        int tx = -font.width(text) / 2, ty = -font.lineHeight / 2;
        g.drawString(font, text, tx + 1, ty + 1, 渲染工具.调整透明度(颜色_文字阴影, alpha), false);
        g.drawString(font, text, tx, ty, 渲染工具.调整透明度(颜色_文字, alpha), false);
        pose.popPose();
    }

    private void 绘制进度(GuiGraphics g, float value, float alpha) {
        g.fill(窗口左, 窗口顶, 窗口右, 窗口底, 渲染工具.调整透明度(颜色_槽底, alpha));
        if (value > 0) {
            int end = 窗口左 + Math.round((窗口右 - 窗口左) * value);
            g.fill(窗口左, 窗口顶, end, 窗口底, 渲染工具.调整透明度(计算渐变颜色(value), alpha));
        }
        if (value > 0.8f) {
            float flash = 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 200.0);
            g.fill(窗口左, 窗口顶, 窗口右, 窗口底, 渲染工具.调整透明度(0xFFFF0000, alpha * flash * 0.3f));
        }
    }

    private int 计算渐变颜色(float percent) {
        if (percent <= 0.5f) {
            float t = percent * 2f;
            return 颜色插值(颜色_纯净, 颜色_中等, t);
        } else {
            float t = (percent - 0.5f) * 2f;
            return 颜色插值(颜色_中等, 颜色_污浊, t);
        }
    }

    private int 颜色插值(int colorA, int colorB, float t) {
        int aA = (colorA >> 24) & 0xFF;
        int rA = (colorA >> 16) & 0xFF;
        int gA = (colorA >> 8) & 0xFF;
        int bA = colorA & 0xFF;

        int aB = (colorB >> 24) & 0xFF;
        int rB = (colorB >> 16) & 0xFF;
        int gB = (colorB >> 8) & 0xFF;
        int bB = colorB & 0xFF;

        int a = (int) (aA + (aB - aA) * t);
        int r = (int) (rA + (rB - rA) * t);
        int g = (int) (gA + (gB - gA) * t);
        int b = (int) (bA + (bB - bA) * t);

        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // ==================== I可编辑HUD 实现 ====================

    @Override
    public String 获取HUD标识() {
        return HUD_ID;
    }

    @Override
    public Component 获取显示名称() {
        return 本地化工具.GUI("hud.corruption");
    }

    @Override
    public boolean 当前是否显示(Player player) {
        return 是否显示污浊度(player);
    }

    @Override
    public int[] 获取当前位置() {
        int[] 尺寸 = 获取尺寸();
        return 布局.限制在屏幕内(布局.获取X(), 布局.获取Y(), 尺寸[0], 尺寸[1]);
    }

    @Override
    public void 设置位置(int x, int y) {
        布局.设置位置(x, y);
    }

    @Override
    public int[] 获取默认位置() {
        return 布局.获取默认位置();
    }

    @Override
    public int[] 获取尺寸() {
        boolean 横向 = 布局.获取方向() == HUD方向.横向;
        float 比例 = 布局.显示倍率();
        return new int[]{(int) ((横向 ? 基础宽度 : 基础高度) * 比例),
                (int) ((横向 ? 基础高度 : 基础宽度) * 比例)};
    }

    @Override
    public boolean 支持方向切换() {
        return true;
    }

    @Override
    public HUD方向 获取方向() {
        return 布局.获取方向();
    }

    @Override
    public void 设置方向(HUD方向 direction) {
        布局.设置方向(direction);
    }

    @Override
    public boolean 支持缩放() {
        return true;
    }

    @Override
    public float 获取缩放() {
        return 布局.获取缩放();
    }

    @Override
    public void 设置缩放(float scale) {
        布局.设置缩放(scale);
    }

    @Override
    public float 获取最小缩放() {
        return 布局.获取最小缩放();
    }

    @Override
    public float 获取最大缩放() {
        return 布局.获取最大缩放();
    }

    @Override
    public void 进入编辑模式() {
        编辑模式 = true;
        布局.开始编辑();
    }

    @Override
    public void 退出编辑模式(boolean save) {
        if (save) {
            布局.保存编辑();
        } else {
            布局.取消编辑();
        }
        编辑模式 = false;
    }

    @Override
    public boolean 是否编辑模式() {
        return 编辑模式;
    }

    @Override
    public void 重置为默认() {
        布局.重置为默认();
    }

    @Override
    public boolean 坐标在HUD上(double mouseX, double mouseY) {
        return mouseX >= 渲染X && mouseX <= 渲染X + 渲染宽度
                && mouseY >= 渲染Y && mouseY <= 渲染Y + 渲染高度;
    }

    @Override
    public void 绘制编辑边框(GuiGraphics graphics, boolean selected) {
        int color = selected ? 渲染工具.颜色_金色 : 0xFFFFFF00;
        渲染工具.绘制边框矩形(graphics, 渲染X - 2, 渲染Y - 2,渲染宽度 + 4, 渲染高度 + 4, color, 0, 2);
    }
}
