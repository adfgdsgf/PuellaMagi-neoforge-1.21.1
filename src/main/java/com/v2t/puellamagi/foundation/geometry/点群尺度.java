package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** 加权中心二阶矩。以等效实心球或轴对称柱体描述分布，仅用位置和权重，与观察方向无关。 */
public final class 点群尺度 {
    private double 量,x,y,z,xx,yy,zz,xy,xz,yz;
    private int 数量;

    public void 纳入(Vec3 p,double 权重) {
        if(!(权重>0)) return;
        数量++;
        double dx=p.x-x,dy=p.y-y,dz=p.z-z;
        double 比=权重/(量+权重),w=量*比;
        x+=dx*比; y+=dy*比; z+=dz*比;
        xx+=dx*dx*w; yy+=dy*dy*w; zz+=dz*dz*w;
        xy+=dx*dy*w; xz+=dx*dz*w; yz+=dy*dz*w;
        量+=权重;
    }

    public int 数量() {return 数量;}
    public double 球半径() {return 量==0?0:sqrt(5*(xx+yy+zz)/(3*量));}

    // 轴向方差 a，横向两轴方差各为 b。迹为 a+2b，偏差为 |a-b|。
    private double 偏差() {
        return sqrt(((xx-yy)*(xx-yy)+(yy-zz)*(yy-zz)+(zz-xx)*(zz-xx))/2+3*(xy*xy+xz*xz+yz*yz));
    }

    public double 截面半径() {return 量==0?0:2*sqrt(max(0,(xx+yy+zz-偏差())/(3*量)));}
    public double 轴长() {return 量==0?0:2*sqrt((xx+yy+zz+2*偏差())/量);}
}
