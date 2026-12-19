package com.v2t.puellamagi.foundation.client.ui;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/** 引号与正文一起参与排版。窄处先按语句分行，保留界面字库和字距。 */
public final class 风味引文 {
    private 风味引文() {}

    public static void 绘制(GuiGraphics g, Font 字体, Component 内容, int 中心, int 顶, int 限宽, boolean 亮) {
        int 引色 = 亮 ? 0xe3c59f : 0x9c8ba4;
        var 引号 = Style.EMPTY.withColor(引色);
        var 文字 = Component.literal("「").setStyle(引号)
                .append(内容.copy().withStyle(ChatFormatting.ITALIC).withColor(亮 ? 0xd0cddd : 0x9996af))
                .append(Component.literal("」").setStyle(引号));
        float 比例 = .91f;
        int 宽 = (int)(限宽 / 比例);
        var 行 = 字体.split(文字, 宽);
        var 栈 = g.pose();
        栈.pushPose();
        栈.translate(中心, 顶, 0);
        栈.scale(比例, 比例, 1);
        int 高 = 行.size() * (字体.lineHeight + 2);
        栈.pushPose();
        栈.mulPose(new org.joml.Quaternionf().rotationZ((float)Math.PI / 2));
        // 分层羽化上下边缘，星盘的细线在字下淡去。
        for (int i = 0; i < 6; i++) {
            int 半宽 = 宽 / 2 + i;
            g.fillGradient(-i, -半宽, 高 - 2 + i, 0, 0x00100f28, 0x29100f28);
            g.fillGradient(-i, 0, 高 - 2 + i, 半宽, 0x29100f28, 0x00100f28);
        }
        栈.popPose();
        int y = 0;
        for (var 句 : 行) {
            g.drawString(字体, 句, -字体.width(句)/2, y, 0xffffff, true);
            y += 字体.lineHeight + 2;
        }
        栈.popPose();
    }
}
