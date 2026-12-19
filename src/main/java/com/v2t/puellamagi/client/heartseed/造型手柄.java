package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.heartseed.flow.造型编辑;
import com.v2t.puellamagi.client.heartseed.flow.造型编辑.用途;
import net.minecraft.client.gui.GuiGraphics;

import static java.lang.Math.*;

final class 造型手柄 {
    private 造型手柄() {}

    static void 绘制(GuiGraphics g,造型编辑 编辑,int mx,int my) {
        var 悬停=编辑.命中(mx,my);
        for(var 柄:编辑.手柄组().reversed()) {
            int x=(int)round(柄.屏().x),y=(int)round(柄.屏().y);
            boolean 焦点=柄.equals(悬停);
            int 光=焦点?0xffffffff:柄.编号()==编辑.选中()?0xffffe4a8:0xffa6e8ff;
            switch(柄.操作()) {
                case 大小 -> {
                    int r=(int)round(柄.半径());
                    for(int i=0;i<4;i++) {
                        double a=i*PI/2;
                        画板图元.弧(g,x,y,r,r,a-.66,a+.66,焦点?光:0xbafde4ac);
                    }
                    int 偏=(int)round(r/sqrt(2));
                    画板图元.菱形(g,x+偏,y-偏,3,0xff20204e);
                    画板图元.菱形(g,x+偏,y-偏,2,光);
                }
                case 插入 -> {
                    画板图元.菱形(g,x,y,焦点?6:5,0xc42d2557);
                    g.fill(x-2,y,x+3,y+1,光);
                    g.fill(x,y-2,x+1,y+3,光);
                }
                case 支点,节点 -> {
                    int r=柄.操作()==用途.支点?5:4;
                    画板图元.菱形(g,x,y,r+1,0xff181a41);
                    画板图元.菱形(g,x,y,r,光);
                    画板图元.菱形(g,x,y,r-1,0xff303664);
                    画板图元.菱形(g,x,y,焦点?2:1,光);
                }
            }
        }
    }
}
