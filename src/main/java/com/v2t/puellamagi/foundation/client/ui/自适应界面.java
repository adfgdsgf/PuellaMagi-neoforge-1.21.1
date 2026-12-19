package com.v2t.puellamagi.foundation.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 页面仅使用设计坐标。原版 Screen.width/height 仍表示真实界面尺寸，便于弹窗与其它模组定位。 */
public abstract class 自适应界面 extends Screen {
    protected final int 版宽, 版高;
    private 界面画幅 视口;
    private int 窗宽, 窗高;

    protected 自适应界面(Component 标题,int 宽,int 高) {
        super(标题);
        版宽=宽;
        版高=高;
    }

    @Override protected void init() {
        super.init();
        font=界面字体.获取();
    }

    protected float 画幅占比() { return 1; }

    protected final 界面画幅 画幅() {
        if (视口==null || 窗宽!=width || 窗高!=height) {
            窗宽=width;
            窗高=height;
            视口=版宽==0 ? new 界面画幅(width,height,1,0,0) : 界面画幅.适配(width,height,版宽,版高,5,画幅占比());
        }
        return 视口;
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        var 画幅 = 画幅();
        画幅.开始(g);
        try {
            绘制页面(g,画幅.横(mx),画幅.纵(my),partial);
        } finally {
            g.pose().popPose();
        }
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        var f=画幅();
        return 点击页面(f.局部横(x),f.局部纵(y),button);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        var f=画幅();
        return 松开页面(f.局部横(x),f.局部纵(y),button);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        var f=画幅();
        return 拖动页面(f.局部横(x),f.局部纵(y),button,dx/f.比例(),dy/f.比例());
    }

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        var f=画幅();
        return 滚动页面(f.局部横(x),f.局部纵(y),dx,dy);
    }

    @Override public void mouseMoved(double x,double y) {
        var f=画幅();
        super.mouseMoved(f.局部横(x),f.局部纵(y));
    }

    protected void 绘制页面(GuiGraphics g,int x,int y,float partial) { super.render(g,x,y,partial); }
    protected boolean 点击页面(double x,double y,int button) { return super.mouseClicked(x,y,button); }
    protected boolean 松开页面(double x,double y,int button) { return super.mouseReleased(x,y,button); }
    protected boolean 拖动页面(double x,double y,int button,double dx,double dy) { return super.mouseDragged(x,y,button,dx,dy); }
    protected boolean 滚动页面(double x,double y,double dx,double dy) { return super.mouseScrolled(x,y,dx,dy); }
}
