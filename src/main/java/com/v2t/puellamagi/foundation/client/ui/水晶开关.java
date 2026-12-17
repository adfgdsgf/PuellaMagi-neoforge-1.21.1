package com.v2t.puellamagi.foundation.client.ui;

import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.RenderType;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** 只保存动画起点，开关值与无障碍描述均从配置草稿读取。 */
public final class 水晶开关 extends Button {
    private static final 界面外观.图块 底座 = new 界面外观.图块(
            资源工具.GUI纹理("controls/switch"), 1942, 809, 10, 114, 1922, 580, 170);
    public static final int 宽 = 32;
    private static final int 高 = 14, 时长 = 160;
    private final BooleanSupplier 开启;
    private float 起点;
    private long 开始;

    public 水晶开关(int x, int y, int h, BooleanSupplier state, Supplier<Component> label, Runnable toggle) {
        super(x, y, 宽, h, label.get(), button -> {
            toggle.run();
            button.setMessage(label.get());
        }, DEFAULT_NARRATION);
        开启 = state;
        起点 = state.getAsBoolean() ? 1 : 0;
    }

    @Override public void onPress() {
        long now = Util.getMillis();
        起点 = 进度(now);
        开始 = now;
        super.onPress();
    }

    private float 进度(long now) {
        float t = Math.clamp((now - 开始) / (float)时长, 0f, 1f);
        return 起点 + ((开启.getAsBoolean() ? 1 : 0) - 起点) * t * t * (3 - 2 * t);
    }

    @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        int x = getX(), y = getY() + (height - 高) / 2;
        float t = 进度(Util.getMillis());
        float center = 6 + (宽 - 12) * t;
        float opacity = active ? alpha : alpha * 0.48f;
        boolean hot = active && isHoveredOrFocused();
        底座.显示(g, x, y, 宽, 高, opacity, hot ? 1.22f : 1);
        if (t > 0) {
            // 整条渐变一次提交，保留两端切角。
            var matrix = g.pose().last().pose();
            var vertices = g.bufferSource().getBuffer(RenderType.gui());
            for (int i = 1; i < 宽 - 1; i++) {
                float distance = (i + 0.5f - center) / 10;
                int a = Math.round(opacity * t * (32 + 116 / (1 + distance * distance)));
                int inset = i < 3 || i >= 宽 - 3 ? 3 : 2;
                int color = (a << 24) | (active ? 0xE45B9D : 0x978899);
                vertices.addVertex(matrix, x + i, y + inset, 0).setColor(color);
                vertices.addVertex(matrix, x + i, y + 高 - inset, 0).setColor(color);
                vertices.addVertex(matrix, x + i + 1, y + 高 - inset, 0).setColor(color);
                vertices.addVertex(matrix, x + i + 1, y + inset, 0).setColor(color);
            }
            g.flush();
        }
        g.pose().pushPose();
        g.pose().translate(x + center - 3, y + 1.5f, 0);
        滑块外观.宝石.显示(g, 0, 0, 6, 11, opacity, (hot ? 0.92f : 0.63f) + 0.37f * t);
        g.pose().popPose();
    }
}
