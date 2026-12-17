package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.config.客户端配置;
import net.minecraft.client.gui.GuiGraphics;
import com.v2t.puellamagi.foundation.client.ui.滑块外观;

/** 转速只影响边缘自动移动。拖动期间预览，松手才写入本机。 */
final class 画板转速条 {
    private final int 左,右,中;
    private double 倍率=客户端配置.画板转速.get();

    画板转速条(int left,int right,int y) {
        左=left+21;
        右=right-4;
        中=y;
    }

    double 倍率() { return 倍率; }

    boolean 命中(double x,double y) {
        return x>=左-5 && x<=右+5 && Math.abs(y-中)<=8;
    }

    void 调整(double x) {
        double rate=Math.clamp((x-左)/(右-左),0,1)*客户端配置.画板最高倍率;
        倍率=Math.abs(rate-1)<.05 ? 1 : rate;
    }

    void 保存() {
        if (倍率==客户端配置.画板转速.get()) return;
        客户端配置.画板转速.set(倍率);
        客户端配置.SPEC.save();
    }

    void 绘制(GuiGraphics g,boolean active) {
        int cx=左-15;
        double t=倍率/客户端配置.画板最高倍率;
        double angle=Math.PI*(1+t);
        int color=active ? 画板图元.亮 : 画板图元.蓝;
        画板图元.弧(g,cx,中+3,6,6,Math.PI,Math.TAU,0xffc1a8d9);
        画板图元.线(g,cx,中+3,cx+5*Math.cos(angle),中+3+5*Math.sin(angle),color);
        画板图元.菱形(g,cx,中+3,1,color);
        滑块外观.水平(g,左,右,中,t,active);
    }
}
