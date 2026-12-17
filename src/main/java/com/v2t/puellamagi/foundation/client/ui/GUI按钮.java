package com.v2t.puellamagi.foundation.client.ui;

import com.v2t.puellamagi.foundation.client.render.渲染工具;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 原版控件和队伍页即时绘制共享同一按钮外观。 */
public final class GUI按钮 extends net.minecraft.client.gui.components.Button {
    public GUI按钮(Builder builder) { super(builder); }

    @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partialTick) {
        界面外观.按钮(g, getX(), getY(), width, height, active && isHoveredOrFocused(), false, active ? alpha : alpha * 0.55f);
        renderString(g, net.minecraft.client.Minecraft.getInstance().font,
                (Math.round(alpha * 255) << 24) | (active ? 0xFFF2FA : 0x968BA4));
    }

    public static boolean 绘制(GuiGraphics graphics, Font font,int x, int y, int w, int h,
                               Component text, int mouseX, int mouseY) {
        return 绘制(graphics, font, x, y, w, h, text, mouseX, mouseY,
                false, true);
    }

    /**
     * 绘制按钮（完整参数）
     *
     * @param graphics 绘图上下文
     * @param font 字体
     * @param x 位置X
     * @param y 位置Y
     * @param w 宽度
     * @param h 高度
     * @param text 按钮文字
     * @param mouseX 鼠标X
     * @param mouseY 鼠标Y
     * @param danger 是否危险样式（红色系）
     * @param enabled 是否可用
     * @return 鼠标是否悬停在按钮上（禁用时始终返回false）
     */
    public static boolean 绘制(GuiGraphics graphics, Font font,
                               int x, int y, int w, int h,
                               Component text, int mouseX, int mouseY,
                               boolean danger, boolean enabled) {
        return 绘制文字按钮(graphics, font, x, y, w, h, text, mouseX, mouseY,
                danger ? 0xFF8888 : 0xFFF2FA, enabled);
    }

    public static boolean 绘制文字按钮(GuiGraphics graphics, Font font,
                                   int x, int y, int w, int h,
                                   Component text, int mouseX, int mouseY,
                                   int textColor, boolean enabled) {
        boolean hover = enabled && 命中检测(mouseX, mouseY, x, y, w, h);
        界面外观.按钮(graphics, x, y, w, h, hover, false, enabled ? 1 : 0.55f);
        绘制标签(graphics, font, text, x, y, w, h, enabled ? textColor : 0x968BA4);

        return hover;
    }

    public static void 绘制标签(GuiGraphics g, Font font, Component text, int x, int y, int w, int h, int color) {
        renderScrollingString(g, font, text, x + 2, y, x + w - 2, y + h, color);
    }

    // ==================== 命中检测 ====================

    /**
     * 检测按钮是否被点击
     * 与绘制方法配合使用，传入相同的坐标和尺寸
     *
     * @param mouseX 鼠标X
     * @param mouseY 鼠标Y
     * @param x 按钮X
     * @param y 按钮Y
     * @param w 按钮宽度
     * @param h 按钮高度
     * @return 是否命中
     */
    public static boolean 命中检测(int mouseX, int mouseY, int x, int y, int w, int h) {
        return 渲染工具.鼠标在区域内(mouseX, mouseY, x, y, w, h);
    }

    // ==================== 自适应布局 ====================

    /**
     * 计算自适应按钮宽度
     * 当按钮总宽度超过可用空间时，等比缩小每个按钮
     *
     * @param 原始宽度 每个按钮的原始宽度数组
     * @param 可用总宽度 容器可用的总宽度
     * @param 间距 按钮之间的间距
     * @return 调整后的宽度数组
     */
    public static int[] 计算自适应宽度(int[] 原始宽度, int 可用总宽度, int 间距) {
        if (原始宽度.length == 0) return new int[0];

        int totalOriginal = 0;
        for (int w : 原始宽度) {
            totalOriginal += w;
        }
        int totalGaps = (原始宽度.length - 1) * 间距;
        int totalNeeded = totalOriginal + totalGaps;

        int[] result = new int[原始宽度.length];

        if (totalNeeded <= 可用总宽度) {
            // 不需要缩放
            System.arraycopy(原始宽度, 0, result, 0, 原始宽度.length);
        } else {
            // 等比缩放按钮宽度（间距不缩）
            int availableForButtons = 可用总宽度 - totalGaps;
            for (int i = 0; i < 原始宽度.length; i++) {
                result[i] = Math.max(16, 原始宽度[i] * availableForButtons / totalOriginal);
            }
        }
        return result;
    }

}
