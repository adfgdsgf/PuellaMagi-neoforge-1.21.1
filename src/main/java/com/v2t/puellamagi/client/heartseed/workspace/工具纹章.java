package com.v2t.puellamagi.client.heartseed.workspace;

import static java.lang.Math.*;
import static com.v2t.puellamagi.client.heartseed.workspace.样品光绘.*;

/** 同一圈星轨上的工具。中间纹样在局部坐标绘制，不依赖客户端字体符号。 */
enum 工具纹章 {
    描线,撤回,召回,保存,预设,新建,移除,确认,上一页,下一页;

    void 绘制(悬浮书页.绘制 画,double x,double y,double r,int 色,boolean 亮,boolean 可用,double 时) {
        double k=可用?1:.4;
        if (亮) {
            画.光(x,y,r*2.2,色,.31);
            画.弧(x,y,r*1.32,r*1.32,时,时+PI*.71,雪,.88);
            画.弧(x,y,r*1.32,r*1.32,时+PI,时+PI*1.71,雪,.88);
        }
        画.底(x,y,r,r,亮?0x153363:0x0e1736,.88);
        画.光(x,y,r,色,.17*k);
        画.弧(x,y,r,r,0,TAU,色,k*.87);
        if (r>=10) {
            for (int i=0;i<4;i++) {
                double a=i*PI/2;
                画.弧(x,y,r*.86,r*.86,a+.11,a+PI/2-.11,色,k*.51);
                double u=cos(a),v=sin(a);
                画.线(x+r*u,y+r*v,x+r*(1.18*u+.11*v),y+r*(1.18*v-.11*u),金,k*.92);
                画.线(x+r*u,y+r*v,x+r*(1.18*u-.11*v),y+r*(1.18*v+.11*u),金,k*.92);
                if(i==3||亮) 画.星(x+r*u*1.2,y+r*v*1.2,亮?3:1.8,金);
            }
        }
        var 符=new 纹路(画,x,y,r*.073,亮?雪:色,k);
        switch(this) {
            case 描线 -> {
                符.连(-6,7,-1,-1,5,-6);
                符.连(-4,3,-4,-2,-2,-5,2,-7,7,-7,6,-3,3,-2,5,-2,3,1,0,2,-4,3);
                符.连(-4,6,0,5,5,6);
                画.星(x+r*.39,y+r*.39,1.8,雪);
            }
            case 撤回 -> {
                画.弧(x,y,r*.445,r*.445,-PI*.81,PI*.74,符.色,k);
                符.连(-5,-7,-5,-3,-1,-3);
            }
            case 召回 -> {
                for(int i:new int[]{-1,1}) 符.连(i*4,-5,i*7,0,i*4,5);
                画.星(x,y,r*.4,符.色);
            }
            case 保存 -> {
                符.连(-7,2,-6,6,6,6,7,2);
                符.连(0,-8,0,2);
                符.连(-4,-2,0,2,4,-2);
                符.连(-4,8,4,8);
            }
            case 预设 -> {
                for(int i:new int[]{-1,1}) 符.连(0,6,i*3,4,i*8,4,i*8,-5,i*4,-5,0,-3,0,6);
                画.星(x,y-r*.47,2.3,雪);
            }
            case 新建 -> {
                符.连(-7,0,7,0);
                符.连(0,-7,0,7);
                画.星(x,y,2.2,雪);
            }
            case 移除 -> { 符.连(-5,-5,5,5); 符.连(-5,5,5,-5); }
            case 确认 -> 符.连(-7,0,-2,5,7,-6);
            case 上一页 -> 符.连(3,-7,-4,0,3,7);
            case 下一页 -> 符.连(-3,-7,4,0,-3,7);
        }
    }

    private record 纹路(悬浮书页.绘制 画,double x,double y,double k,int 色,double 亮) {
        void 连(double... 点) {
            for (int i=2;i<点.length;i+=2)
                画.线(x+k*点[i-2],y+k*点[i-1],x+k*点[i],y+k*点[i+1],色,亮);
        }
    }
}
