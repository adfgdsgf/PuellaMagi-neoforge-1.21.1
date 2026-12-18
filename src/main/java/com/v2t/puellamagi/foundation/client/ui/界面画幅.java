package com.v2t.puellamagi.foundation.client.ui;

import net.minecraft.client.gui.GuiGraphics;

/** 以设计稿为坐标系。绘制与点击、拖动、滚轮共用一份窗口变换。 */
public record 界面画幅(int 宽, int 高, float 比例, float 左, float 上) {
    public static 界面画幅 适配(int 窗宽,int 窗高,int 宽,int 高,int 留边) {
        return 适配(窗宽,窗高,宽,高,留边,1);
    }

    public static 界面画幅 适配(int 窗宽,int 窗高,int 宽,int 高,int 留边,float 占比) {
        if (!(占比>0 && 占比<=1)) throw new IllegalArgumentException("Invalid viewport ratio");
        if (宽<=0 || 高<=0 || 留边<0) throw new IllegalArgumentException("Invalid viewport");
        float 比例 = 占比 * Math.min(Math.max(1,窗宽-留边*2f)/宽,Math.max(1,窗高-留边*2f)/高);
        return new 界面画幅(宽,高,比例,(窗宽-宽*比例)/2,(窗高-高*比例)/2);
    }

    public double 局部横(double x) { return (x-左)/比例; }
    public double 局部纵(double y) { return (y-上)/比例; }
    public int 横(double x) { return (int)Math.floor(局部横(x)); }
    public int 纵(double y) { return (int)Math.floor(局部纵(y)); }

    public void 开始(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(左,上,0);
        g.pose().scale(比例,比例,1);
    }
}
