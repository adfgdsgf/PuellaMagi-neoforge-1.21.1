package com.v2t.puellamagi.foundation.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.client.gui.GuiGraphics;
import com.v2t.puellamagi.foundation.client.ui.界面外观.图块;

/** 原图以 UV 取景。轨道只伸缩中段，宝石中心与原版 AbstractSliderButton 的拖动坐标一致。 */
public final class 滑块外观 {
    static final 图块 轨道 = new 图块(资源工具.GUI纹理("slider/track"), 2172, 724, 9, 339, 2154, 46, 32);
    static final 图块 宝石 = new 图块(资源工具.GUI纹理("slider/thumb"), 1254, 1254, 362, 136, 528, 981, 0);
    // 原版鼠标映射在两端各预留 4 个 GUI 单位。
    private static final int 把手宽 = 8, 把手高 = 15, 显示端宽 = 把手宽 / 2, 显示高度 = 6;

    private 滑块外观() {}

    /** 端点是把手中心可到达的范围，供直接按画布坐标拖动的控件使用。 */
    public static void 水平(GuiGraphics g,int left,int right,int y,double value,boolean hot) {
        绘制(g,left-显示端宽,y-把手高/2,right-left+把手宽,把手高,Math.clamp(value,0,1),1,true,hot,1);
    }

    public static void 垂直(GuiGraphics g,int x,int top,int bottom,double value,boolean hot) {
        var pose=g.pose();
        pose.pushPose();
        try {
            pose.translate(x,bottom,0);
            pose.mulPose(new org.joml.Quaternionf().rotateZ(-net.minecraft.util.Mth.HALF_PI));
            水平(g,0,bottom-top,0,value,hot);
        } finally { pose.popPose(); }
    }

    static void 绘制(GuiGraphics g, int x, int y, int w, int h, double value, double limit,
                   boolean active, boolean highlighted, float alpha) {
        绘制(g,x,y,w,h,value,limit,active,highlighted,alpha,0);
    }

    static void 绘制(GuiGraphics g,int x,int y,int w,int h,double value,double limit,
                   boolean active,boolean highlighted,float alpha,double zero) {
        if (w < 把手宽 || alpha <= 0) return;
        int cy = y + h / 2;
        int top = cy - 显示高度 / 2;
        int length = w - 把手宽;
        int start = x + 显示端宽;
        int center = start + (int)Math.round(length * value);
        float opacity = active ? alpha : alpha * 0.45f;
        boolean hot = active && highlighted;
        try {
            g.setColor(1, 1, 1, opacity);
            RenderSystem.enableBlend();
            轨道.画(g, x, top, w, 显示高度);
            g.setColor(1, 1, 1, 1);
            int end = start + (int)Math.round(length * limit);
            if (end < start + length) {
                g.fill(end,top,x+w,top+显示高度,(Math.round(opacity*170)<<24) | 0x10091B);
                g.fill(end,top,end+1,top+显示高度,(Math.round(opacity*205)<<24) | 0xE2BD90);
            }
            int tint = Math.round(opacity * 255) << 24;
            int 原点=start+(int)Math.round(length*zero);
            if(原点>start && 原点<start+length)
                g.fill(原点,top-1,原点+1,top+显示高度+1,tint | 0xFFE2AA);
            if(center<原点) {
                g.fill(center,cy-1,原点,cy+1,tint | (hot?0xA5EEFF:0x87ACD8));
            } else if(center>原点) {
                int color = hot ? 0xEEABDB : 0xB88BCC;
                g.fill(原点,cy-1,Math.min(center,end),cy+1,tint | color);
                if (center > end) g.fill(end,cy-1,center,cy+1,tint | 0xE15A74);
            }
            float light = hot ? 1f : 0.9f;
            g.setColor(light, light, light, opacity);
            RenderSystem.enableBlend();
            宝石.画(g, center - 把手宽 / 2, cy - 把手高 / 2, 把手宽, 把手高);
        } finally {
            g.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
    }
}
