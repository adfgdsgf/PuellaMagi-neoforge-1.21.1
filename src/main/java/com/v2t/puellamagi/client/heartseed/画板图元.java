package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.weave.布线余量;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.joml.Quaternionf;

/** 画板的路径、方向标和按钮图形。 */
final class 画板图元 {
    private 画板图元() {}
    static final int 蓝=0xff94e5ff, 金=0xffffc073, 红=0xffe15a74, 亮=0xffffe7bb;

    static int 颜色(布线余量.状况 state) {
        return switch (state) {
            case 可布设 -> 蓝;
            case 暂占 -> 金;
            case 超限 -> 红;
        };
    }

    static void 线(GuiGraphics g,double ax,double ay,double bx,double by,int color) {
        double length=Math.hypot(bx-ax,by-ay);
        if (length<1e-6) return;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(ax,ay,0);
        pose.mulPose(new Quaternionf().rotateZ((float)Math.atan2(by-ay,bx-ax)));
        pose.scale((float)(length+.35),.5f,1);
        g.fill(0,-1,1,1,color);
        pose.popPose();
    }

    static void 菱形(GuiGraphics g,int x,int y,int size,int color) {
        for (int d=-size;d<=size;d++) {
            int w=size-Math.abs(d);
            g.fill(x-w,y+d,x+w+1,y+d+1,color);
        }
    }

    static void 弧(GuiGraphics g,int x,int y,int a,int b,double start,double end,int color) {
        for (int i=0;i<32;i++) {
            double v=start+(end-start)*i/32, w=start+(end-start)*(i+1)/32;
            线(g,x+a*Math.cos(v),y+b*Math.sin(v),x+a*Math.cos(w),y+b*Math.sin(w),color);
        }
    }

    enum 图标 {
        方案(null),
        撤销("coil.button.undo"), 删除("coil.button.delete"), 清空("coil.button.clear"),
        取消("gui.puellamagi.button.cancel"), 保存("gui.puellamagi.button.save"),
        单人("coil.button.single"), 环视("coil.button.panorama"), 摊开("coil.button.unfold"),
        归正("coil.button.reset_view");

        final Component 名称;

        图标(String key) {
            名称 = key == null ? null : Component.translatable(key);
        }

        void 绘制(GuiGraphics g,int x,int y,int index,int c) {
            switch (this) {
                case 单人 -> {
                    弧(g,x,y-3,2,2,0,Math.TAU,c);
                    弧(g,x,y+4,5,4,Math.PI,Math.TAU,c);
                    线(g,x-5,y+4,x+5,y+4,c);
                }
                case 环视 -> {
                    for (int offset=-6;offset<=6;offset+=4) {
                        菱形(g,x+offset,y-3,1,c);
                        线(g,x+offset,y-1,x+offset,y+4,c);
                    }
                }
                case 摊开 -> {
                    for (int i=-1;i<=1;i++) 线(g,x+6*i,y-4,x+6*i,y+4,c);
                    for (int i=-1;i<=1;i++) 线(g,x-6,y+4*i,x+6,y+4*i,c);
                }
                case 归正 -> {
                    弧(g,x,y,5,5,-2.9,2.3,c);
                    线(g,x-6,y-1,x-3,y-1,c);
                    线(g,x-6,y-1,x-6,y-4,c);
                    菱形(g,x,y,1,c);
                }
                case 方案 -> {
                    com.v2t.puellamagi.foundation.client.ui.界面外观.方案标记(g,x,y,index,c);
                }
                case 撤销 -> {
                    弧(g,x,y+1,5,4,-Math.PI/2,Math.PI*.68,c);
                    线(g,x-5,y-3,x,y-3,c);
                    线(g,x-5,y-3,x-2,y-6,c);
                    线(g,x-5,y-3,x-2,y,c);
                }
                case 清空 -> {
                    for (int j=-1;j<=1;j++) 线(g,x-6,y+j*3,x+6,y+j*3,c);
                    线(g,x-5,y+5,x+5,y-5,c);
                }
                case 删除 -> {
                    g.fill(x-5,y-4,x+6,y-3,c);
                    g.fill(x-2,y-6,x+3,y-5,c);
                    线(g,x-4,y-2,x-3,y+5,c);
                    线(g,x+4,y-2,x+3,y+5,c);
                    线(g,x-3,y+5,x+3,y+5,c);
                    线(g,x,y-1,x,y+3,c);
                }
                case 取消 -> {
                    线(g,x-4,y-4,x+4,y+4,c);
                    线(g,x+4,y-4,x-4,y+4,c);
                }
                case 保存 -> {
                    线(g,x-5,y,x-1,y+4,c);
                    线(g,x-1,y+4,x+6,y-4,c);
                }
            }
        }
    }

    static void 余量条(GuiGraphics g,int x,int y,int width,布线余量 budget,double used) {
        double scale=width/Math.max(1,Math.max(used,budget.上限()));
        int free=(int)Math.floor(budget.可用()*scale);
        int max=(int)Math.floor(budget.上限()*scale);
        int drawn=(int)Math.ceil(used*scale);
        g.fill(x,y-2,x+width,y+3,0xff161326);
        g.fill(x,y-1,x+max,y+2,0xff273a51);
        g.fill(x+free,y-1,x+max,y+2,0xff684755);
        g.fill(x,y-1,x+Math.min(free,drawn),y+2,蓝);
        if (drawn>free) g.fill(x+free,y-1,x+Math.min(max,drawn),y+2,金);
        if (drawn>max) g.fill(x+max,y-1,x+drawn,y+2,红);
        菱形(g,x+free,y,2,亮);
        菱形(g,x+max,y,2,亮);
        if (drawn>0) 菱形(g,x+drawn,y,3,颜色(budget.判定(used)));
    }
}
