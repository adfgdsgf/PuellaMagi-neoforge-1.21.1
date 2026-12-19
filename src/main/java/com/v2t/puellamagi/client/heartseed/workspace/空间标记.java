package com.v2t.puellamagi.client.heartseed.workspace;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** 在世界中连接两个实际位置。细丝的摆幅与长度成比例，端点始终落在两端。 */
final class 空间标记 {
    private 空间标记() {}

    static void 环弧(空间画笔 笔,空间取景 视,com.v2t.puellamagi.system.heartseed.workspace.魔力试样 样,
                   Vec3 端,double 时,int 色) {
        var a=样.中心().subtract(样.环心());
        var b=端.subtract(样.环心());
        double 长=a.distanceTo(b);
        if (长<.08) return;
        for (int 侧:new int[]{-1,1}) {
            var 上=视.投影(样.中心());
            for (int i=1;i<=56;i++) {
                double t=i/56d;
                var 差=a.lerp(b,t);
                double 径=a.length()*(1-t)+b.length()*t;
                double 幅=sin(PI*t)*min(1,长*.5);
                var 点=样.环心().add(差.lerp(差.normalize().scale(径),min(1,差.length()/max(.01,径)*2)))
                        .add(样.下().scale(幅*(.12+侧*.093*cos(时*.64+3*t))));
                var 下=视.投影(点);
                double 波=abs(t-(时*.31+.5*侧+1)%1);
                笔.线(上,下,1.52,色,.39+.56*exp(-波*波*280));
                if(波<.009) 笔.星(下,4,色,.95);
                上=下;
            }
        }
    }

    static void 牵引(空间画笔 笔,空间取景 视,Vec3 从,Vec3 到,Vec3 侧,double 时,int 色,boolean 手持) {
        double 长=从.distanceTo(到);
        if (长 < .08) return;
        double 幅=min(长,2)*(手持?.044:.083);
        for(int s=-1;s<=1;s+=2) {
            var 前=视.投影(从);
            for(int i=1;i<=46;i++) {
                double t=i/46d;
                double 弯=sin(PI*t)*幅;
                var 点=从.lerp(到,t).add(0,-弯,0).add(侧.scale(弯*s*(.6+.38*cos(时*3-TAU*t))));
                var 后=视.投影(点);
                double 波=t-((时*(手持?1.35:.42)+.5*s+1)%1);
                笔.线(前,后,手持?2.2:1.31,色,(手持?.72:.41)+.41*exp(-波*波*165));
                if(s==1 && abs(波)<.011) 笔.星(后,手持?6:3.8,色,.94);
                前=后;
            }
        }
    }
}
