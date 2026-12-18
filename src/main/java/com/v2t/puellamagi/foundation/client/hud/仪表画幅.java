package com.v2t.puellamagi.foundation.client.hud;

import net.minecraft.client.Minecraft;

/** 16:9 基准取 1080p、四倍 GUI。始终等比，超宽屏不横向拉伸。 */
public record 仪表画幅(int 宽, int 高) {
    public static 仪表画幅 当前() {
        var 窗 = Minecraft.getInstance().getWindow();
        return new 仪表画幅(窗.getGuiScaledWidth(),窗.getGuiScaledHeight());
    }

    public float 基准() { return Math.min(宽 / 480f, 高 / 270f); }
    public float 显示倍率(float 个人倍率) { return 基准() * 个人倍率; }

    public record 偏移(float 横, float 纵) {
        public static final 偏移 原位 = new 偏移(0,0);
        public int 横距(仪表画幅 幅) { return Math.round(横 * 幅.宽); }
        public int 纵距(仪表画幅 幅) { return Math.round(纵 * 幅.高); }
    }

    public 偏移 记录(int dx,int dy) {
        return new 偏移(dx/(float)Math.max(1,宽),dy/(float)Math.max(1,高));
    }
}
