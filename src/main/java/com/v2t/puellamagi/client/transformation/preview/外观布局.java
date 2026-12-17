package com.v2t.puellamagi.client.transformation.preview;

/** 以整个目录计算布局。筛选时保持格子大小不变，刷新或改变窗口尺寸才重排。 */
public record 外观布局(int left, int top, int preview, int width, int gridHeight, int columns, int rows) {
    private static final int GAP = 9;
    private static final int TOOLBARS = 122;
    private static final int MIN_CARD_WIDTH = 56;
    private static final int MIN_CARD_HEIGHT = 72;

    public static 外观布局 fit(int width, int height, int count) {
        int available = Math.min(width - 32, 730);
        int h = Math.clamp(height - TOOLBARS - 22, MIN_CARD_HEIGHT, 288);
        int preview = Math.min(available / 3, Math.clamp((h + 26) * 4 / 5, 108, 230));
        int list = available - preview - GAP;
        int capacity = Math.max(1, (list - GAP) / MIN_CARD_WIDTH);
        int rows = Math.clamp(Math.ceilDiv(count, capacity), 1, h / MIN_CARD_HEIGHT);
        int columns = Math.clamp(Math.ceilDiv(count, rows), 1, capacity);
        int cardWidth = Math.max(MIN_CARD_WIDTH, (h / rows) * 2 / 3);
        int grid = Math.min(list, Math.max(MIN_CARD_WIDTH * 3 + GAP, columns * cardWidth + GAP));
        int full = preview + GAP + grid;
        return new 外观布局((width - full) / 2, (height - h - TOOLBARS) / 2, preview, full, h, columns, rows);
    }

    public record 格子(int x, int y, int width, int height) {}

    public int capacity() { return columns * rows; }

    public 格子 cell(int index) {
        java.util.Objects.checkIndex(index, capacity());
        int col = index % columns, row = index / columns;
        int x = col * gridWidth() / columns, y = row * gridHeight / rows;
        int right = (col + 1) * gridWidth() / columns;
        int lower = (row + 1) * gridHeight / rows;
        return new 格子(listLeft() + x, gridTop() + y, right - x - 3, lower - y - 3);
    }

    public int listLeft() { return left + preview + GAP; }
    public int listWidth() { return width - preview - GAP; }
    public int gridWidth() { return listWidth() - GAP; }
    public int gridTop() { return top + 46; }
    public int bottom() { return gridTop() + gridHeight; }
    public boolean overPreview(double x, double y) {
        return x >= left && x < left + preview && y >= top + 20 && y < bottom();
    }
}
