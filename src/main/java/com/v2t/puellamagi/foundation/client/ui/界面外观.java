package com.v2t.puellamagi.foundation.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** 每张图在原画中的有效区域。横向组件固定两端，只拉伸中段。 */
public final class 界面外观 {
    private 界面外观() {}

    public record 图块(ResourceLocation 图, int 原宽, int 原高, int u, int v, int 宽, int 高, int 端宽) {
        public int 显示端宽(int w, int h) {
            return Math.min(w / 2, Math.round((float)端宽 * h / 高));
        }

        public void 画(GuiGraphics g, int x, int y, int w, int h) {
            int edge = 显示端宽(w, h);
            if (edge > 0) {
                g.blit(图, x, y, edge, h, (float)u, (float)v, 端宽, 高, 原宽, 原高);
                g.blit(图, x+w-edge, y, edge, h, (float)(u+宽-端宽), (float)v, 端宽, 高, 原宽, 原高);
            }
            if (w > 2 * edge) {
                g.blit(图, x+edge, y, w-2*edge, h, (float)(u+端宽), (float)v, 宽-2*端宽, 高, 原宽, 原高);
            }
        }

        // 角块单独缩放，边带只沿长度拉伸，避免小尺寸丢失金属框和内沿。
        public void 九切(GuiGraphics g, int x, int y, int w, int h, int 源边高, int dx, int dy, float alpha, float light) {
            if (alpha <= 0 || w <= 0 || h <= 0) return;
            dx = Math.min(dx, w / 2);
            dy = Math.min(dy, h / 2);
            g.setColor(light, light, light, alpha);
            RenderSystem.enableBlend();
            try {
                for (int row = 0; row < 3; row++) {
                    int sy = row == 0 ? 0 : row == 1 ? 源边高 : 高 - 源边高;
                    int ty = row == 0 ? 0 : row == 1 ? dy : h - dy;
                    for (int col = 0; col < 3; col++) {
                        int sx = col == 0 ? 0 : col == 1 ? 端宽 : 宽 - 端宽;
                        int tx = col == 0 ? 0 : col == 1 ? dx : w - dx;
                        g.blit(图, x + tx, y + ty, col == 1 ? w - 2 * dx : dx, row == 1 ? h - 2 * dy : dy,
                                (float)(u + sx), (float)(v + sy), col == 1 ? 宽 - 2 * 端宽 : 端宽,
                                row == 1 ? 高 - 2 * 源边高 : 源边高, 原宽, 原高);
                    }
                }
            } finally {
                g.setColor(1, 1, 1, 1);
                RenderSystem.disableBlend();
            }
        }

        public void 显示(GuiGraphics g, int x, int y, int w, int h, float alpha, float 亮度) {
            if (alpha <= 0 || w <= 0 || h <= 0) return;
            g.setColor(亮度, 亮度, 亮度, alpha);
            RenderSystem.enableBlend();
            try {
                画(g, x, y, w, h);
            } finally {
                g.setColor(1, 1, 1, 1);
                RenderSystem.disableBlend();
            }
        }
    }

    private static 图块 按键(String name) {
        return new 图块(资源工具.技能管理GUI(name), 2172, 724, 12, 123, 2148, 472, 98);
    }

    private static 图块 方槽(String name) {
        return new 图块(资源工具.技能管理GUI(name), 1254, 1254, 66, 82, 1122, 1122, 96);
    }

    private static final 图块 普通 = 按键("button_normal"), 悬停 = 按键("button_hover"), 选中 = 按键("button_selected");
    private static final 图块 空槽 = 方槽("slot"), 亮槽 = 方槽("slot_hover"), 目标槽 = 方槽("slot_selected");
    private static final 图块 面板 = new 图块(资源工具.技能管理GUI("background"), 1564, 1006, 0, 19, 1564, 969, 0);
    private static final 图块 内板 = new 图块(资源工具.技能管理GUI("detail"), 1602, 982, 8, 12, 1588, 960, 0);
    private static final 图块 线 = new 图块(资源工具.技能管理GUI("divider"), 1586, 992, 48, 476, 1490, 38, 0);

    public static void 主面板(GuiGraphics g, int x, int y, int w, int h) {
        面板.显示(g, x, y, w, h, 1, 1);
    }

    public static void 详情(GuiGraphics g, int x, int y, int w, int h) {
        内板.显示(g, x, y, w, h, 1, 1);
    }

    public static void 分隔线(GuiGraphics g, int x, int y, int w) {
        线.显示(g, x, y, w, 4, 1, 1);
    }

    public static void 方案标记(GuiGraphics g,int x,int y,int index,int color) {
        for (int i=0;i<=index;i++) {
            int cx=x+(2*i-index)*3;
            for (int d=-2;d<=2;d++) {
                int w=2-Math.abs(d);
                g.fill(cx-w,y+d,cx+w+1,y+d+1,color);
            }
        }
    }

    public static void 按钮(GuiGraphics g, int x, int y, int w, int h, boolean hover, boolean selected, float alpha) {
        if (selected) {
            选中.显示(g, x, y, w, h, alpha, hover ? 1.17f : 1);
        } else {
            普通.显示(g, x, y, w, h, alpha, 1);
            if (hover) 悬停.显示(g, x, y, w, h, alpha * 0.65f, 1);
        }
    }

    public static void 快捷键(GuiGraphics g, net.minecraft.client.gui.Font font, String key,
                           int x, int y, int size, int color, int shadow) {
        // 靠右下角的铭牌定位，预留阴影，避免和中心的技能图标相叠。
        float scale = size * 0.32f / Math.max(font.lineHeight, font.width(key) + 1);
        float inset = 槽边(size) * 0.45f;
        g.pose().pushPose();
        g.pose().translate(x + size - inset, y + size - inset, 100);
        g.pose().scale(scale, scale, 1);
        int left = -font.width(key) - 1;
        g.drawString(font, key, left + 1, 1 - font.lineHeight, shadow, false);
        g.drawString(font, key, left, -font.lineHeight, color, false);
        g.pose().popPose();
    }

    public static int 槽边(int size) {
        return Math.max(1, Math.round(size * 0.16f));
    }

    public static void 槽位(GuiGraphics g, int x, int y, int size, boolean hover, boolean selected, float alpha) {
        float light = selected ? 1.08f + 0.08f * (float)Math.sin(net.minecraft.Util.getMillis() / 300.0) : 1;
        图块 slot = selected ? 目标槽 : hover ? 亮槽 : 空槽;
        int edge = 槽边(size);
        slot.九切(g, x, y, size, size, slot.端宽, edge, edge, alpha, light);
    }
}
