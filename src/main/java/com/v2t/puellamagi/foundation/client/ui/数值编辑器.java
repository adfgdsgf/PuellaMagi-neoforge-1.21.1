package com.v2t.puellamagi.foundation.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.Util;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** 输入框是唯一草稿。拖动、滚轮、手动输入都经过同一校验和变更通知。 */
public final class 数值编辑器 extends AbstractSliderButton {
    private static final int 最大长度 = 64;
    public final GUI输入框 输入;
    private final double 最小, 步长;
    private double 最大, 上限;
    private double 对数单位;
    private double 当前;

    public 数值编辑器(Font font, int x, int y, int w, int h, int 输入宽, Component name,
                    String raw, double min, double max, double fallback, double step,
                    Predicate<String> valid, Consumer<String> changed) {
        super(x, y, w - 输入宽 - 4, h, Component.empty(), 0);
        最小 = min;
        步长 = step;
        上限 = max;
        当前 = valid.test(raw) ? Double.parseDouble(raw) : fallback;
        // 无实际上限的规格只映射常用量程，精确输入仍可使用完整合法范围。
        最大 = max == Integer.MAX_VALUE || max >= Long.MAX_VALUE
                ? Math.min(max, Math.max(当前, min + 10 * Math.max(step, Math.abs(fallback)))) : max;
        同步位置();
        输入 = new GUI输入框(font, x + w - 输入宽, y, 输入宽, h, name) {
            private long 上次点击;
            private String 编辑前;

            @Override public void setFocused(boolean focused) {
                if (focused && !isFocused()) 编辑前 = getValue();
                super.setFocused(focused);
            }

            @Override public void onClick(double mx, double my) {
                long now = Util.getMillis();
                if (!isFocused() || now - 上次点击 < 250) {
                    moveCursorToEnd(false);
                    setHighlightPos(0);
                } else {
                    super.onClick(mx, my);
                }
                上次点击 = now;
            }

            @Override public boolean keyPressed(int key, int scan, int mods) {
                if (isFocused() && key == GLFW.GLFW_KEY_ESCAPE) {
                    setValue(编辑前);
                    return true;
                }
                return super.keyPressed(key, scan, mods);
            }

            @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
                return 数值编辑器.this.mouseScrolled(mx, my, dx, dy);
            }
        };
        输入.状态(() -> valid.test(输入.getValue()), () -> !raw.equals(输入.getValue()));
        输入.setMaxLength(最大长度);
        输入.setValue(raw);
        输入.setResponder(s -> {
            boolean ok = valid.test(s);
            if (ok) {
                当前 = Double.parseDouble(s);
                同步位置();
            }
            changed.accept(s);
        });
    }

    /** 量程决定数值在轨道上的位置，可用上限只约束拖动和微调。 */
    public void 量程(double max,boolean logarithmic) {
        最大 = max;
        对数单位 = logarithmic ? (最小 > 0 ? 最小 : 1) : 0;
        同步位置();
    }

    public void 可用上限(double limit) { 上限 = limit; }

    private double 刻度(double delta) { return 对数单位 > 0 ? Math.log1p(delta / 对数单位) : delta; }
    private double 位置(double number) {
        if (number >= 最大) return 1;
        return number <= 最小 ? 0 : 刻度(number-最小)/刻度(最大-最小);
    }
    private void 同步位置() { value = 最大 > 最小 ? 位置(当前) : 0; }

    private void 更新(double next) {
        int scale = BigDecimal.valueOf(步长).stripTrailingZeros().scale();
        var rounded = BigDecimal.valueOf(next).setScale(scale, RoundingMode.HALF_UP);
        var number = rounded.max(BigDecimal.valueOf(最小)).min(BigDecimal.valueOf(上限)).stripTrailingZeros();
        String text = number.toPlainString();
        输入.setValue(text.length() > 最大长度 ? number.toString() : text);
    }

    @Override public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        滑块外观.绘制(graphics, getX(), getY(), getWidth(), getHeight(), value, 位置(上限),
                active, isHoveredOrFocused(), alpha);
    }

    @Override protected void applyValue() {
        double delta = value * 刻度(最大 - 最小);
        更新(最小 + (对数单位 > 0 ? Math.expm1(delta) * 对数单位 : delta));
    }
    @Override protected void updateMessage() {}

    public void 微调(int steps) {
        更新(当前 + steps * 步长);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int steps = GUI滚动条.滚轮步数(horizontal, vertical);
        if (steps == 0 || !active) return false;
        微调(Screen.hasShiftDown() ? steps * 10 : steps);
        return true;
    }
}
