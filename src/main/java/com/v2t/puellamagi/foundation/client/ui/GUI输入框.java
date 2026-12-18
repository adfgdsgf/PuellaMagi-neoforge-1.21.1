package com.v2t.puellamagi.foundation.client.ui;

import com.v2t.puellamagi.foundation.client.render.渲染工具;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;

/** 替换原版背景和选区着色，保留 EditBox 的文字排版、滚动和输入处理。 */
public class GUI输入框 extends EditBox {
    private static final 界面外观.图块 玻璃 = new 界面外观.图块(
            资源工具.GUI纹理("controls/input"), 2172, 724, 12, 158, 2150, 405, 56);
    private final Font 字体;
    private BooleanSupplier 有效 = () -> true, 已修改 = () -> false;
    private boolean 可编辑 = true, 可清空;

    public GUI输入框(Font font, int x, int y, int w, int h, Component name) {
        super(font, x, y, w, h, name);
        字体 = font;
    }

    public void 状态(BooleanSupplier valid, BooleanSupplier dirty) {
        有效 = valid;
        已修改 = dirty;
    }

    public void 启用清空() { 可清空 = true; }
    private boolean 显示清空() { return 可清空 && 可编辑 && !getValue().isEmpty(); }

    public boolean 内容有效() { return 有效.getAsBoolean(); }

    @Override public void setEditable(boolean editable) {
        super.setEditable(editable);
        可编辑 = editable;
    }

    // 原版通过 isBordered 决定是否绘制背景，内部 bordered 仍保留光标和点击的四像素边距。
    @Override public boolean isBordered() { return false; }
    @Override public int getInnerWidth() { return Math.max(1, width - 8 - (显示清空() ? height : 0)); }

    @Override public void onClick(double x, double y) {
        if (显示清空() && x >= getRight() - height) setValue("");
        else super.onClick(x, y);
    }

    @Override protected void renderHighlight(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.fill(Math.min(x1, x2), y1, Math.max(x1, x2), y2, 0x886C43BB);
    }

    @Override public void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        if (!isVisible()) return;
        int x = getX(), y = getY(), right = getRight(), bottom = getBottom();
        boolean enabled = active && 可编辑;
        boolean valid = 有效.getAsBoolean();
        玻璃.九切(g, x, y, width, height, 14, 3, 1, alpha, enabled ? 1 : 0.52f);
        if (!enabled) g.fill(x + 1, y + 1, right - 1, bottom - 1, 0x60161616);
        int tint = !enabled ? 0 : !valid ? 0xDDC14E65 : isFocused() ? 0xCCEEABED : isHovered() ? 0x668B81B0 : 0;
        if (tint != 0) {
            g.fill(x + 2, y, right - 2, y + 1, tint);
            g.fill(x + 2, bottom - 1, right - 2, bottom, tint);
            g.fill(x, y + 2, x + 1, bottom - 2, tint);
            g.fill(right - 1, y + 2, right, bottom - 2, tint);
        }
        if (已修改.getAsBoolean()) g.fill(right - 6, y + 1, right - 3, y + 3, 0xFFFFD693);
        if (显示清空()) {
            g.drawCenteredString(字体, "×", right - height / 2, y + (height - 8) / 2,
                    isHovered() && mx >= right - height ? 0xFFB5DE : 0xBEAACF);
        }
        setTextColor(!enabled ? 0x887E93 : valid ? 0xFFF4FF : 0xFF8798);
        渲染工具.局部裁剪(g, x + 2, y + 1, x + 6 + getInnerWidth(), bottom - 1);
        try {
            super.renderWidget(g, mx, my, partial);
        } finally {
            g.disableScissor();
        }
    }
}
