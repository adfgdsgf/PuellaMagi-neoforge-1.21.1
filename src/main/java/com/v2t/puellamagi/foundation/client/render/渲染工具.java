//文件路径: src/main/java/com/v2t/puellamagi/util/渲染工具.java

package com.v2t.puellamagi.foundation.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * GUI渲染工具类
 * 提供通用的绘制方法，避免重复代码
 */
public final class 渲染工具 {
    private 渲染工具() {}

    /** GuiGraphics 的裁剪框使用全屏坐标。缩放或平移过的控件必须先转换到同一坐标系。 */
    public static void 局部裁剪(GuiGraphics g,int 左,int 上,int 右,int 下) {
        var m = g.pose().last().pose();
        var a = m.transformPosition(左,上,0,new org.joml.Vector3f());
        var b = m.transformPosition(右,下,0,new org.joml.Vector3f());
        g.enableScissor(Math.round(a.x),Math.round(a.y),Math.round(b.x),Math.round(b.y));
    }

    // ==================== 锚点系统 ====================

    /**
     * 屏幕锚点（九宫格）
     */
    public enum 锚点 {
        左上, 上中, 右上,
        左中, 正中, 右中,
        左下, 下中, 右下
    }

    /**
     * 计算锚点的基准坐标
     * @param anchor 锚点
     * @param screenW 屏幕宽度
     * @param screenH 屏幕高度
     * @return [x, y] 基准坐标
     */
    public static int[] 计算锚点坐标(锚点 anchor, int screenW, int screenH) {
        int x = switch (anchor) {
            case 左上, 左中, 左下 -> 0;
            case 上中, 正中, 下中 -> screenW / 2;
            case 右上, 右中, 右下 -> screenW;};
        int y = switch (anchor) {
            case 左上, 上中, 右上 -> 0;
            case 左中, 正中, 右中 -> screenH / 2;
            case 左下, 下中, 右下 -> screenH;
        };
        return new int[]{x, y};
    }

    /**
     * 计算元素的实际绘制坐标
     * 根据锚点和偏移自动调整位置
     *
     * @param anchor 锚点
     * @param offsetX X偏移
     * @param offsetY Y偏移
     * @param elementW 元素宽度
     * @param elementH 元素高度
     * @param screenW 屏幕宽度
     * @param screenH 屏幕高度
     * @return [x, y] 实际绘制坐标
     */
    public static int[] 计算实际坐标(锚点 anchor, int offsetX, int offsetY,int elementW, int elementH, int screenW, int screenH) {
        int[] base = 计算锚点坐标(anchor, screenW, screenH);
        int x = base[0] + offsetX;
        int y = base[1] + offsetY;

        // 右侧锚点：向左偏移元素宽度
        if (anchor == 锚点.右上|| anchor == 锚点.右中 || anchor == 锚点.右下) {
            x -= elementW;
        }
        // 中间锚点：向左偏移半个元素宽度
        if (anchor == 锚点.上中 || anchor == 锚点.正中 || anchor == 锚点.下中) {
            x -= elementW / 2;
        }
        // 下方锚点：向上偏移元素高度
        if (anchor == 锚点.左下 || anchor == 锚点.下中 || anchor == 锚点.右下) {
            y -= elementH;
        }
        // 中间锚点：向上偏移半个元素高度
        if (anchor == 锚点.左中 || anchor == 锚点.正中 || anchor == 锚点.右中) {
            y -= elementH / 2;
        }

        return new int[]{x, y};
    }

    // ==================== 区域判断 ====================

    /**
     * 判断鼠标是否在指定区域内
     */
    public static boolean 鼠标在区域内(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    // ==================== 矩形绘制 ====================

    /**
     * 绘制纯色矩形
     */
    public static void 绘制矩形(GuiGraphics gui, int x, int y, int w, int h, int color) {
        gui.fill(x, y, x + w, y + h, color);
    }

    /**
     * 绘制带边框的矩形
     * @param borderColor 边框颜色
     * @param fillColor 填充颜色（0表示透明）
     * @param borderWidth 边框宽度
     */
    public static void 绘制边框矩形(GuiGraphics gui, int x, int y, int w, int h,int borderColor, int fillColor, int borderWidth) {
        // 填充
        if ((fillColor & 0xFF000000) != 0) {
            gui.fill(x + borderWidth, y + borderWidth,
                    x + w - borderWidth, y + h - borderWidth, fillColor);
        }
        // 边框 - 上
        gui.fill(x, y, x + w, y + borderWidth, borderColor);
        // 边框 - 下
        gui.fill(x, y + h - borderWidth, x + w, y + h, borderColor);
        // 边框 - 左
        gui.fill(x, y + borderWidth, x + borderWidth, y + h - borderWidth, borderColor);
        // 边框 - 右
        gui.fill(x + w - borderWidth, y + borderWidth, x + w, y + h - borderWidth, borderColor);
    }

    /**
     * 绘制简单边框矩形（1像素边框）
     */
    public static void 绘制边框矩形(GuiGraphics gui, int x, int y, int w, int h, int borderColor) {
        绘制边框矩形(gui, x, y, w, h, borderColor, 0, 1);
    }

    // ==================== 文本绘制 ====================

    /**
     * 绘制居中文本
     */
    public static void 绘制居中文本(GuiGraphics gui, Font font, Component text, int centerX, int y, int color) {
        int textWidth = font.width(text);
        gui.drawString(font, text, centerX - textWidth / 2, y, color);
    }

    /**
     * 绘制右对齐文本
     */
    public static void 绘制右对齐文本(GuiGraphics gui, Font font, Component text, int rightX, int y, int color) {
        int textWidth = font.width(text);
        gui.drawString(font, text, rightX - textWidth, y, color);
    }

    /**
     * 绘制自动换行文本
     * @param maxWidth 最大宽度
     * @return 实际绘制的行数
     */
    public static int 绘制换行文本(GuiGraphics gui, Font font, Component text,
                                   int x, int y, int maxWidth, int color) {
        List<FormattedCharSequence> lines = font.split(text, maxWidth);
        int lineHeight = font.lineHeight + 2;

        for (int i = 0; i < lines.size(); i++) {
            gui.drawString(font, lines.get(i), x, y + i * lineHeight, color);
        }

        return lines.size();
    }

    /**
     * 绘制带阴影的文本
     */
    public static void 绘制阴影文本(GuiGraphics gui, Font font, Component text,
                                    int x, int y, int color, int shadowColor) {
        gui.drawString(font, text, x + 1, y + 1, shadowColor, false);
        gui.drawString(font, text, x, y, color, false);
    }

    /**
     * 在指定中心点按缩放倍率绘制「横竖都居中」的文本，带自定义阴影色（通用）
     *
     * <p>原版 {@code drawString} 字号固定、且只能开关默认阴影。世界锚定类 HUD（头顶数字标签等）
     * 需要让数字<b>随距离缩放</b>并精确居中，本方法用 {@code PoseStack.scale} 实现缩放，
     * 用"偏移 1 像素画两遍"实现可指定颜色的阴影。</p>
     *
     * <h2>用法</h2>
     * 传入世界投影后的屏幕中心点 (centerX, centerY) 与该项的距离缩放倍率即可，
     * 文本会以该点为几何中心绘制，缩放围绕中心进行（不会偏移）。
     *
     * @param gui       绘图上下文
     * @param font      字体
     * @param text      文本
     * @param centerX   居中点 X（文本几何中心）
     * @param centerY   居中点 Y
     * @param 缩放       缩放倍率（含距离缩放 × 字号基准缩放，由调用方算好）
     * @param color     文字 ARGB 颜色
     * @param shadowColor 阴影 ARGB 颜色
     */
    public static void 绘制缩放居中文本(GuiGraphics gui, Font font, String text,
                                        float centerX, float centerY, float 缩放,
                                        int color, int shadowColor) {
        if (text == null || text.isEmpty() || 缩放 <= 0f) return;

        int 文本宽 = font.width(text);
        // 可见字高：行高末约 2px 是行距/descender 空白，计入会让字形整体偏下，
        // 故扣除后再做垂直居中，使数字/大写等无下伸笔画的文本视觉真正居中
        int 可见字高 = Math.max(1, font.lineHeight - 2);

        gui.pose().pushPose();
        // 先平移到居中点，再缩放：保证缩放围绕该点而非屏幕原点
        gui.pose().translate(centerX, centerY, 0);
        gui.pose().scale(缩放, 缩放, 1f);

        // 以 (0,0) 为几何中心：左上角 = -半宽, -半高（用四舍五入取整，
        // 避免 (int) 对负值向零取整把文本整体往右下挪半像素）
        int x = Math.round(-文本宽 / 2f);
        int y = Math.round(-可见字高 / 2f);

        // 自定义阴影（偏移 1 像素，缩放坐标系内）+ 前景
        gui.drawString(font, text, x + 1, y + 1, shadowColor, false);
        gui.drawString(font, text, x, y, color, false);

        gui.pose().popPose();
    }

    // ==================== 图标与纹理 ====================

    /**
     * 绘制技能图标
     * @param icon 图标资源路径
     * @param x 左上角X
     * @param y 左上角Y
     * @param size 图标尺寸
     */
    public static void 绘制技能图标(GuiGraphics gui, ResourceLocation icon, int x, int y, int size) {
        RenderSystem.enableBlend();
        gui.blit(icon, x, y, 0, 0, size, size, size, size);
        RenderSystem.disableBlend();
    }

    /**
     * 绘制技能图标（带冷却遮罩）
     * @param cooldownPercent 冷却百分比0.0~1.0，0=可用，1=完全冷却
     */
    public static void 绘制技能图标带冷却(GuiGraphics gui, ResourceLocation icon,
                                          int x, int y, int size, float cooldownPercent) {
        // 先绘制图标
        绘制技能图标(gui, icon, x, y, size);

        // 绘制冷却遮罩
        if (cooldownPercent > 0) {
            int maskHeight = (int) (size * cooldownPercent);
            int maskY = y + size - maskHeight;
            // 半透明黑色遮罩
            gui.fill(x, maskY, x + size, y + size, 0x80000000);
        }
    }

    /**
     * 绘制空槽位背景
     */
    public static void 绘制空槽位(GuiGraphics gui, int x, int y, int size) {
        // 深色背景
        gui.fill(x, y, x + size, y + size, 0xFF1A1A1A);
        // 边框
        绘制边框矩形(gui, x, y, size, size, 0xFF3A3A3A);}

    /**
     * 绘制选中槽位高亮
     */
    public static void 绘制槽位高亮(GuiGraphics gui, int x, int y, int size, int color) {
        绘制边框矩形(gui, x - 1, y - 1, size + 2, size + 2, color, 0, 2);
    }

    // ==================== 动画辅助 ====================

    /**
     * 计算渐变动画值
     * @param current 当前值
     * @param target 目标值
     * @param speed 速度（0~1之间，越大越快）
     * @return 新的当前值
     */
    public static float 动画插值(float current, float target, float speed) {
        if (Math.abs(target - current) < 0.001f) {
            return target;
        }
        return current + (target - current) * speed;
    }

    // ==================== 颜色工具 ====================

    /**
     * 创建带透明度的颜色
     * @param rgb RGB颜色值（0x000000 ~ 0xFFFFFF）
     * @param alpha 透明度（0~255）
     * @return ARGB颜色值
     */
    public static int 颜色带透明度(int rgb, int alpha) {
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    /**
     * 调整颜色透明度
     * @param argb 原ARGB颜色
     * @param alphaMultiplier 透明度乘数（0~1）
     */
    public static int 调整透明度(int argb, float alphaMultiplier) {
        int alpha = (argb >> 24) & 0xFF;
        alpha = (int) (alpha * alphaMultiplier);
        return (alpha << 24) | (argb & 0xFFFFFF);
    }

    // ==================== 常用颜色常量 ====================

    public static final int 颜色_白色 = 0xFFFFFFFF;
    public static final int 颜色_黑色 = 0xFF000000;
    public static final int 颜色_灰色 = 0xFF808080;
    public static final int 颜色_深灰 = 0xFF404040;
    public static final int 颜色_浅灰 = 0xFFC0C0C0;
    public static final int 颜色_红色 = 0xFFFF0000;
    public static final int 颜色_绿色 = 0xFF00FF00;
    public static final int 颜色_蓝色 = 0xFF0000FF;
    public static final int 颜色_黄色 = 0xFFFFFF00;
    public static final int 颜色_品红 = 0xFFFF00FF;
    public static final int 颜色_金色 = 0xFFFFD700;

    // GUI专用颜色
    public static final int 颜色_槽位背景 = 0xFF1A1A1A;
    public static final int 颜色_槽位边框 = 0xFF3A3A3A;
    public static final int 颜色_槽位选中 = 0xFFFFD700;
    public static final int 颜色_冷却遮罩 = 0x80000000;
    public static final int 颜色_文字阴影 = 0xFF202020;

    // ==================== 层级渲染 ====================

    /**
     * 预定义z层级常量
     * 用于解决 fill() 和 drawString() z-level不同导致遮罩被文字穿透的问题
     *
     * Minecraft中drawString 的z比 fill 高，
     * 因此覆盖层必须整体提升z才能盖住底层文字。
     */
    public static final int Z_层级_默认 = 0;
    public static final int Z_层级_浮动面板 = 200;
    public static final int Z_层级_弹窗 = 400;
    public static final int Z_层级_提示框 = 600;

/**
 * 在指定z层级执行渲染
 * 内部自动 pushPose/popPose，防止遗漏
 *
 *使用示例：
 *渲染工具.在层级渲染(graphics, 渲染工具.Z_层级_弹窗, () -> {
 *       graphics.fill(...);  // 遮罩
 *       graphics.drawString(...);  // 文字
 * 同一层级内的所有渲染都在该z层
 *   });
        *
        * @param gui 绘图上下文
        * @param zOffset z轴偏移量
        * @param 渲染动作 要执行的渲染逻辑
        */
public static void 在层级渲染(GuiGraphics gui, int zOffset, Runnable 渲染动作) {
        gui.pose().pushPose();
        gui.pose().translate(0, 0, zOffset);
        渲染动作.run();
        gui.pose().popPose();
        }

    // ==================== 环形进度 ====================

    /**
     * 绘制环形进度（通用 · 可复用于冷却环/强度环/任意百分比环）
     *
     * <p>MC 的 {@link GuiGraphics} 无原生画弧 API，本方法用"沿圆周细分排布小方点"近似圆环：
     * 从 12 点钟方向顺时针，按进度铺满对应比例的弧段。点足够密即视觉平滑、跨版本稳定。</p>
     *
     * <h2>用法</h2>
     * 先（可选）用底色画满一整圈作"轨道"，再用前景色按 progress 画弧，即得进度环效果。
     *
     * @param gui      绘图上下文
     * @param centerX  圆心 X
     * @param centerY  圆心 Y
     * @param 半径      环的半径（圆心到点中心的距离）
     * @param progress 进度 0.0~1.0（会被夹紧），0=不画、1=整圈
     * @param 点尺寸    每个方点的边长（像素），越大环越粗
     * @param color    ARGB 颜色
     */
    public static void 绘制环形进度(GuiGraphics gui, float centerX, float centerY,
                                    float 半径, float progress, int 点尺寸, int color) {
        float p = Math.max(0f, Math.min(1f, progress));
        if (p <= 0f || 半径 <= 0f) return;

        // 点数量随半径自适应：保证相邻点间距小于点尺寸，视觉连续不留缝
        int 总点数 = Math.max(12, (int) (2 * Math.PI * 半径 / Math.max(1, 点尺寸 * 0.6f)));
        int 要画的点数 = Math.round(总点数 * p);

        int 半边 = Math.max(1, 点尺寸 / 2);

        for (int i = 0; i < 要画的点数; i++) {
            // 从 12 点钟方向（-90°）顺时针铺点
            double 角度 = -Math.PI / 2 + (2 * Math.PI) * i / 总点数;
            float px = centerX + (float) (Math.cos(角度) * 半径);
            float py = centerY + (float) (Math.sin(角度) * 半径);
            int x = Math.round(px) - 半边;
            int y = Math.round(py) - 半边;
            gui.fill(x, y, x + 点尺寸, y + 点尺寸, color);
        }
    }

    /**
     * 绘制带底轨道的环形进度（先画整圈轨道色，再叠前景进度弧）
     *
     * @param 轨道色 整圈底色（通常半透明暗色），传 0 则不画轨道
     */
    public static void 绘制环形进度带轨道(GuiGraphics gui, float centerX, float centerY,
                                          float 半径, float progress, int 点尺寸,
                                          int 前景色, int 轨道色) {
        if ((轨道色 & 0xFF000000) != 0) {
            绘制环形进度(gui, centerX, centerY, 半径, 1.0f, 点尺寸, 轨道色);
        }
        绘制环形进度(gui, centerX, centerY, 半径, progress, 点尺寸, 前景色);
    }
}
