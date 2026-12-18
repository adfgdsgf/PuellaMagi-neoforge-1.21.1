package com.v2t.puellamagi.client.heartseed.workspace;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** 在世界中连接两个实际位置。细丝的摆幅与长度成比例，端点始终落在两端。 */
final class 空间标记 {
    private 空间标记() {}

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
