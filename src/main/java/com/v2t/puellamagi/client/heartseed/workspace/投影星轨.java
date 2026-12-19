package com.v2t.puellamagi.client.heartseed.workspace;

import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.client.surface.立体投影;
import static com.v2t.puellamagi.client.heartseed.workspace.样品光绘.*;
import static java.lang.Math.*;

/** 轨迹随作品一起转动，标出前后的区别，光点不参与取点。 */
final class 投影星轨 {
    private 投影星轨() {}

    private static Vec3 环点(com.v2t.puellamagi.foundation.client.surface.光幕 台,double 径,double 角,double 高) {
        return 台.世界(new Vec3(.82*径*cos(角),45-高,.82*径*sin(角)));
    }

    private static void 展台(空间画笔 笔,com.v2t.puellamagi.foundation.client.surface.光幕 台,空间取景 视,double 时,double 亮,double 比) {
        var 心=视.投影(环点(台,0,0,0));
        笔.晕(心,24*比,蓝,.44*亮);
        笔.星(心,4.3*比,雪,亮);
        for(int 层=0;层<4;层++) {
            double 径=switch(层) {case 0->22;case 1->43;case 2->48;default->51;};
            int 色=层==1?金:蓝;
            double 转=时*(层%2==0?.1:-.065);
            var 前=视.投影(环点(台,径,转,0));
            for(int i=1;i<=120;i++) {
                double a=i*TAU/120+转;
                var 点=视.投影(环点(台,径,a,0));
                if(层==2 || i%20<16) 笔.线(前,点,层==2?.95:.6,色,(层==2?.85:.5)*亮);
                if(层==2 && i%2==0) {
                    var 内=视.投影(环点(台,径-(i%10==0?4:1.7),a,0));
                    笔.线(内,点,.63,雪,.66*亮);
                    if(i%10==0) 笔.星(点,1.85*比,金,亮);
                }
                if(层==1 && i%10==0) {
                    var 弦=视.投影(环点(台,径,a+PI*5/6,0));
                    笔.线(点,弦,.48,蓝,.29*亮);
                }
                前=点;
            }
        }
        // 由台面向上渐隐的光束在世界中也有纵深，观察者可以绕到投影背后。
        for(int i=0;i<48;i++) {
            double a=i*TAU/48+时*.08;
            double t=(i*.618+时*.22)%1;
            double h=8+20*(.5+.5*sin(3*a+时));
            var 起=视.投影(环点(台,40,a,0));
            var 终=视.投影(环点(台,37,a,h));
            笔.线(起,终,.52,蓝,.18*亮);
            if(i%3==0) 笔.星(视.投影(环点(台,40-7*t,a,t*43)),1.43*比,雪,sin(t*PI)*亮*.81);
        }
    }

    /** 笔径显示在实际取景面上，台面的落影标出深度。 */
    static void 笔尖(空间画笔 笔,雾团投影 台,空间取景 视,Vec3 指针,double 半径,double 时) {
        var 空间=台.空间();
        var 位置=空间.世界(空间.落点(指针,0));
        var 面=空间.取景();
        double r=面.单位()*半径;
        var 前=视.投影(位置.add(面.右().scale(r)));
        for(int j=1;r>0 && j<=48;j++) {
            double a=j*TAU/48;
            var 点=视.投影(位置.add(面.右().scale(r*cos(a))).add(面.下().scale(r*sin(a))));
            笔.线(前,点,.78,雪,.58);
            if(j%12==0) 笔.星(点,1.8,雪,.88);
            前=点;
        }
        var 落=台.落影(位置);
        if(落!=null) {
            for(int i=0;i<16;i++) {
                double t=i/16d;
                笔.线(视.投影(落.lerp(位置,t)),视.投影(落.lerp(位置,t+.035)),.7,金,.65-.25*t);
            }
            笔.星(视.投影(落),3+.45*sin(时*4),金,.96);
        }
    }

    static void 绘制(空间画笔 笔,雾团投影 台,空间取景 视,double 时,double 亮,boolean 转动) {
        环绕(笔,台.展台,视,时,亮,转动,null);
        if(台.掌中()>.01) 环绕(笔,台.掌面,视,时,亮*台.掌中(),转动,台.手位());
    }

    private static void 环绕(空间画笔 笔,立体投影 空间,空间取景 视,double 时,double 亮,boolean 转动,Vec3 手位) {
        var 座=空间.基座();
        double 尺度=空间取景.焦距*座.单位()/max(.3,座.中心().distanceTo(视.眼()));
        double 光=亮*(转动?1:.72);
        var 心=视.投影(座.中心());
        笔.衬光(心,84*尺度,.67*亮);
        if(手位==null) 展台(笔,座,视,时,亮,尺度);
        for(int 层=0;层<2;层++) {
            var 色=层==0?蓝:金;
            double 径=层==0?52:59,偏=层==0?.24:-.53;
            空间取景.点 前=null;
            for(int i=0;i<=80;i++) {
                double a=TAU*i/80+时*(层==0?.16:-.12);
                var 局部=new Vec3(径*cos(a),径*sin(a)*sin(偏),径*sin(a)*cos(偏)).zRot(层==0?.24f:-.37f);
                var 点=视.投影(空间.世界(局部));
                if(前!=null && i%20<15) 笔.线(前,点,.74,色,光*(.27+.53*sin(PI*(i%20)/15)));
                if(i%20==0 && i!=80) 笔.星(点,(i%40==0?2.3:1.25)*尺度,色,光);
                前=点;
            }
        }
        if(手位!=null) {
            var 掌=视.投影(手位);
            笔.星(掌,3.8*尺度,金,亮);
            for(int i=0;i<3;i++) {
                var 旧=掌;
                for(int j=1;j<=20;j++) {
                    double t=j/20d,a=i*TAU/3+时*.85+2*t;
                    var 位=手位.lerp(座.中心(),t).add(座.右().scale(cos(a)*.102*t)).add(座.前().scale(sin(a)*.06*t));
                    var 点=视.投影(位);
                    笔.线(旧,点,.62,i==0?金:蓝,亮*(1-t)*.85);
                    旧=点;
                }
            }
        }
    }
}
