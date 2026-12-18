package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.rope.绳材;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import static com.v2t.puellamagi.client.heartseed.画板图元.*;

/** 固定跨度的小样。相同冲击下的形变和振动周期取决于刚度与线密度。 */
final class 丝线试样 {
    private 丝线试样() {}

    static void 绘制(GuiGraphics g,int left,int top,int right,int bottom,绳材 rope) {
        int mid=(top+bottom)/2, cx=(left+right)/2;
        double period = Math.sqrt(rope.线密度()/rope.抗拉刚度());
        double phase = Util.getMillis()/1000.0/period;
        double amplitude = (bottom-top)*.38/Math.sqrt(1+rope.抗拉刚度());
        double shift = amplitude*Math.sin(phase)*Math.pow(rope.碰撞().轻载恢复系数(),phase%Math.PI/Math.PI);
        // 小样只画能分辨的线，实际截面仍参与振动计算。
        int count=Math.min((int)rope.截面().面积(),Math.max(1,(bottom-top)/2));
        double gap = Math.min(3.0,(bottom-top)*.38/count);
        for (int i=0;i<count;i++) {
            double bend=shift+(i-(count-1)*.5)*gap;
            double px=left,py=mid;
            for (int j=1;j<=32;j++) {
                double t=j/32.0;
                double x=left+(right-left)*t, y=mid+bend*Math.sin(t*Math.PI);
                线(g,px,py-1,x,y-1,0x583574e8);
                线(g,px,py+1,x,y+1,0x583574e8);
                线(g,px,py,x,y,蓝);
                px=x;
                py=y;
            }
        }
        for (int x : new int[]{left,right}) {
            菱形(g,x,mid,4,0xff846b9e);
            菱形(g,x,mid,2,亮);
        }
        int y = mid+(int)Math.round(shift);
        菱形(g,cx,y,5,0x58379fff);
        菱形(g,cx,y,3,蓝);
        菱形(g,cx,y,1,0xffffffff);
    }
}
