package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.foundation.client.ui.界面外观.图块;
import net.minecraft.client.gui.GuiGraphics;

/** 内槽边界使用轨道原稿像素。缩放后与轨道共用同一个取整后的端宽。 */
record 斜端进度条(图块 轨道, int 顶, int 底, int 上沿缩进, int 下沿缩进) {
    void 绘制(GuiGraphics g, int x, int y, int w, int h, 图块 fill, float ratio) {
        轨道.显示(g, x, y, w, h, 1, 1);
        if (ratio > 0) 晶体着色器.绘制填充(g, fill, 计算轮廓(x, y, w, h, ratio));
    }

    轮廓 计算轮廓(int x, int y, int w, int h, float ratio) {
        float sx = (float) 轨道.显示端宽(w, h) / 轨道.端宽();
        float sy = (float) h / 轨道.高();
        float a = 上沿缩进 * sx, b = 下沿缩进 * sx;
        float length = (w - a - b) * ratio;
        // 让前端与右边框平行。极低进度收窄斜角，避免顶点交叉，面积比例仍等于读数。
        float bevel = Math.min(a - b, length * .75f);
        return new 轮廓(x + a, x + b, y + 顶 * sy, (底 - 顶) * sy, length - bevel, length + bevel);
    }

    record 轮廓(float 上起点, float 下起点, float 顶边, float 高, float 上长, float 下长) {
        static 轮廓 矩形(float 左, float 顶, float 宽, float 高) {
            return new 轮廓(左, 左, 顶, 高, 宽, 宽);
        }
    }
}
