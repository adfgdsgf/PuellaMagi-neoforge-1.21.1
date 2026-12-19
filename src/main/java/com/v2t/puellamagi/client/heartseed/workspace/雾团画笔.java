package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** 操作者的笔尖只决定本次扫过的范围，魔力实际扩散和取点范围由分布本身决定。 */
final class 雾团画笔 {
    private static final double 默认半径=8,最小半径=.5;
    private double 半径=默认半径;

    double 半径() {return 半径;}

    void 调整(double 刻度) {
        if(!Double.isFinite(刻度)) return;
        半径=clamp(半径*pow(2,刻度/4),最小半径,魔力分布.空间半径);
    }

    double 步长() {return min(半径,魔力分布.扩散半径)/2;}

    魔力分布.笔点 记录(Vec3 点) {
        return new 魔力分布.笔点(new Vec3(点.x,点.y,0),半径);
    }

    @FunctionalInterface interface 取样 { void 接收(Vec3 点,double 力度); }

    /** 同一条笔迹既可逐格补画，也可反查已有落点的影响范围。 */
    record 笔段(Vec3 起,Vec3 止) {
        double 距离平方(double x,double y) {
            double dx=止.x-起.x,dy=止.y-起.y;
            double u=x-起.x,v=y-起.y;
            double 长方=dx*dx+dy*dy,沿=u*dx+v*dy;
            if(沿<=0) return u*u+v*v;
            if(沿>=长方) {
                u=x-止.x;
                v=y-止.y;
                return u*u+v*v;
            }
            double 垂距=(u*dy-v*dx)/sqrt(长方);
            return 垂距*垂距;
        }
    }

    /** 鼠标在一帧内扫过的整段圆头笔迹。续画与局部加工使用同一个笔尖。 */
    void 扫过(Vec3 起,Vec3 止,取样 处理) {
        处理.接收(止,1);
        var 段=new 笔段(起,止);
        for(int y=(int)ceil(min(起.y,止.y)-半径);y<=max(起.y,止.y)+半径;y++)
            for(int x=(int)ceil(min(起.x,止.x)-半径);x<=max(起.x,止.x)+半径;x++) {
                double 距离平方=段.距离平方(x,y);
                if(距离平方<=半径*半径) 处理.接收(new Vec3(x,y,0),带动(距离平方));
            }
    }

    double 带动(double 距离平方) {
        double 余=max(0,1-距离平方/(半径*半径));
        return 余*余;
    }
}
