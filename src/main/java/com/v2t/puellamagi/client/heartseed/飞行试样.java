package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.physics.有限推力;
import com.v2t.puellamagi.system.heartseed.飞行供给;
import com.v2t.puellamagi.system.heartseed.飞行调配;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import static com.v2t.puellamagi.client.heartseed.画板图元.*;

/** 同样的移动输入依次向前、右转、松手。两条轨迹使用同一比例尺，不参与世界模拟。 */
final class 飞行试样 {
    private static final int 转向 = 12, 松开 = 24, 结束 = 44;
    private static final Vec3 前 = new Vec3(0,0,.98), 右 = new Vec3(.98,0,0);
    private record 条件(有限推力 当前, 有限推力 默认, double 质量, double 重力) {}
    private 条件 上次;
    private Vec3[] 当前, 默认;

    private static Vec3[] 模拟(有限推力 动力, double 质量, double 重力) {
        var 路线 = new Vec3[结束+1];
        路线[0] = Vec3.ZERO;
        Vec3 速度 = Vec3.ZERO;
        for (int i=0;i<结束;i++) {
            var 输入 = i < 转向 ? 前 : i < 松开 ? 右 : Vec3.ZERO;
            速度 = 动力.推进(速度,输入,质量,重力);
            路线[i+1] = 路线[i].add(速度);
        }
        return 路线;
    }

    void 绘制(GuiGraphics g, Font 字体, int x, int y, int w, int h, 飞行供给 供给, 飞行调配 方案,
            boolean 疾飞, double 质量, double 重力) {
        var 新值 = new 条件(供给.分配(疾飞,方案),供给.分配(疾飞,飞行调配.默认),质量,重力);
        if (!新值.equals(上次)) {
            当前 = 模拟(新值.当前,质量,重力);
            默认 = 模拟(新值.默认,质量,重力);
            上次 = 新值;
        }
        double 宽 = Math.max(当前[结束].x, 默认[结束].x);
        double 高 = Math.max(当前[结束].z, 默认[结束].z);
        double 缩放 = Math.min((w-22)/Math.max(1,宽),(h-37)/Math.max(1,高));
        double ox = x + (w-宽*缩放)/2, oy = y + (h-16+高*缩放)/2;
        for (int i=1;i<=5;i++) {
            int a=x+w*i/6,b=y+(h-16)*i/6;
            g.fill(a,y+5,a+1,y+h-20,0x164FD9FF);
            g.fill(x+4,b,x+w-4,b+1,0x164FD9FF);
        }
        for (int i=0;i<结束;i++) {
            if (i%2==0) 线段(g,默认,i,ox,oy,缩放,0xB8E7B87C);
            线段(g,当前,i,ox,oy,缩放,i<松开 ? 0xFF83DAFF : 0xFFCEACFE);
        }
        for (int i : new int[]{0,转向,松开,结束}) {
            var 点 = 当前[i];
            菱形(g,(int)Math.round(ox+点.x*缩放),(int)Math.round(oy-点.z*缩放),2,i==结束 ? 亮 : 蓝);
        }
        double 刻 = (net.minecraft.Util.getMillis()%2400L)/50.0;
        int i = Math.min((int)刻,结束-1);
        var 点 = 当前[i].lerp(当前[i+1],Math.min(1,刻-i));
        int cx=(int)Math.round(ox+点.x*缩放), cy=(int)Math.round(oy-点.z*缩放);
        菱形(g,cx,cy,6,0x355BE4FF);
        菱形(g,cx,cy,4,0x8880DEFF);
        菱形(g,cx,cy,2,0xFFFFFFFF);
        图例(g,字体,x+w/4,y+h-8,"default",金);
        图例(g,字体,x+3*w/4,y+h-8,"tuned",蓝);
    }

    private static void 图例(GuiGraphics g, Font 字体, int x, int y, String key, int 颜色) {
        var 名称 = Component.translatable("flight."+key);
        int 左 = x - 字体.width(名称)/2;
        菱形(g,左-4,y,1,颜色);
        g.drawString(字体,名称,左+1,y-4,颜色);
    }

    private static void 线段(GuiGraphics g, Vec3[] 轨迹, int i, double x, double y, double 比例, int 颜色) {
        var a = 轨迹[i];
        var b = 轨迹[i+1];
        线(g,x+a.x*比例,y-a.z*比例,x+b.x*比例,y-b.z*比例,颜色);
    }
}
