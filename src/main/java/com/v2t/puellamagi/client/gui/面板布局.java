package com.v2t.puellamagi.client.gui;

/** 主面板原画内沿距左右约 2%，上下中央饰件占高度约 4%。 */
record 面板布局(int x, int y, int 宽, int 高, int 行数) {
    static int 横距(int w) { return Math.ceilDiv(w, 50) + 4; }
    static int 纵距(int h) { return Math.ceilDiv(h, 25) + 3; }

    int 内容左() { return x + 横距(宽); }
    int 内容宽() { return 宽 - 2 * 横距(宽); }

    static 面板布局 配置页(int width, int height, int 行高, int 上下栏) {
        int w = Math.min(532, width - 4);
        int h = height - 8;
        int rows = Math.max(1, (h - 2 * 纵距(h) - 上下栏) / 行高);
        int panelHeight = rows * 行高 + 上下栏 + 2 * 纵距(h);
        return new 面板布局((width - w) / 2, (height - panelHeight) / 2, w, panelHeight, rows);
    }
}
