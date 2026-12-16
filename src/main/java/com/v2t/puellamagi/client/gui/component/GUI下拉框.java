// 文件路径: src/main/java/com/v2t/puellamagi/client/gui/component/GUI下拉框.java

package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.util.渲染工具;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** 收起时使用通用按钮。展开层由配置界面统一绘制和分发输入。 */
public final class GUI下拉框 {
    private GUI下拉框() {}
    private static final int 内边距 = 4;

    public static void 绘制展开层(GuiGraphics graphics, Font font,
                                 int x, int 收起底部Y, int w, int 行高,
                                 List<Component> 选项文本, int 选中下标,
                                 int mouseX, int mouseY) {
        int 列表高 = 选项文本.size() * 行高;
        int y = 收起底部Y;

        界面外观.详情(graphics, x, y, w, 列表高);
        int 文本可用宽 = w - 内边距 * 2;
        for (int i = 0; i < 选项文本.size(); i++) {
            int 行Y = y + i * 行高;
            boolean hover = 渲染工具.鼠标在区域内(mouseX, mouseY, x, 行Y, w, 行高);

            if (hover || i == 选中下标) {
                界面外观.按钮(graphics, x, 行Y, w, 行高, hover, i == 选中下标, 1);
            }

            String 文本 = font.plainSubstrByWidth(选项文本.get(i).getString(), 文本可用宽);
            graphics.drawString(font, 文本, x + 内边距,
                    行Y + (行高 - font.lineHeight) / 2 + 1,
                    i == 选中下标 ? 0xFFE1A6 : 0xFFF2FA, false);
        }
    }

    /**
     * 展开层的命中检测。
     *
     * @return 命中的选项下标；未命中返回 -1
     */
    public static int 命中选项(int mouseX, int mouseY,
                              int x, int 收起底部Y, int w, int 行高, int 选项数) {
        int 列表高 = 选项数 * 行高;
        if (!渲染工具.鼠标在区域内(mouseX, mouseY, x, 收起底部Y, w, 列表高)) {
            return -1;
        }
        int 下标 = (mouseY - 收起底部Y) / 行高;
        return (下标 >= 0 && 下标 < 选项数) ? 下标 : -1;
    }
}
