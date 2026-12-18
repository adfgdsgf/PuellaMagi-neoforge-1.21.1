package com.v2t.puellamagi.client.heartseed;

import static java.lang.Math.*;

/** 绘制和拾取共用实际弧线上的采样点。每块画板复用自己的缓冲区。 */
final class 星图曲线 {
    static final int 分段 = 36;
    final double[] 横 = new double[分段+1], 纵 = new double[分段+1], 长 = new double[分段+1];

    void 采样(int a,int b,int x,int y,int 中线) {
        double 跨度 = hypot(x-a,y-b);
        double 弯 = min(64,跨度*.45);
        double 绕 = x<a && abs(y-b)<35 ? (b<中线 ? 1 : -1)*min(34,跨度) : 0;
        for (int i=0; i<=分段; i++) {
            double t = i/(double)分段, s = 1-t;
            横[i] = a+(x-a)*t*t*(3-2*t)+3*s*t*(s-t)*弯;
            纵[i] = b+(y-b)*t*t*(3-2*t)+sin(PI*t)*绕;
            if (i>0) 长[i] = 长[i-1]+hypot(横[i]-横[i-1],纵[i]-纵[i-1]);
        }
    }

    double 距离平方(double x,double y) {
        double 最近=Double.POSITIVE_INFINITY;
        for (int i=1;i<=分段;i++) {
            double dx=横[i]-横[i-1],dy=纵[i]-纵[i-1];
            double px=x-横[i-1],py=y-纵[i-1];
            double 长方=dx*dx+dy*dy;
            double t=长方==0 ? 0 : clamp((px*dx+py*dy)/长方,0,1);
            px-=dx*t;
            py-=dy*t;
            最近=min(最近,px*px+py*py);
        }
        return 最近;
    }
}
