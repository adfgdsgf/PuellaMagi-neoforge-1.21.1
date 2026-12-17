package com.v2t.puellamagi.client.heartseed;

/** 连续的正交视图。相邻视图在两条视轴的角平分线上交接。 */
record 周向画带(int 左,int 单宽,double 朝向) {
    static final int 面数 = 4;
    private static final double 半扇角 = Math.PI/面数;
    private static final double 边界正弦 = Math.sin(半扇角);

    static 周向画带 布置(int from,int to,double radius,double yaw) {
        int pitch=Math.max(1,Math.min((to-from)/面数,(int)Math.round(2*radius*边界正弦)));
        return new 周向画带((from+to-pitch*面数)/2,pitch,yaw);
    }

    int 周宽() { return 单宽*面数; }
    int 右() { return 左+周宽(); }
    private double 起始() { return (朝向-.5)*面数; }
    int 首面() { return (int)Math.floor(起始()+.5); }
    int 末面() { return (int)Math.ceil(起始()+面数-.5); }
    int 分隔(int i) { return Math.round(中心(i)-单宽*.5f); }
    float 中心(int i) { return (float)(左+(i-起始())*单宽); }
    double 方位(int i) { return (double)Math.floorMod(i,面数)/面数; }
    double 半径() { return 单宽/(2*边界正弦); }

    /** 保留圈数，快速横扫多个视角也不会被短弧规则反向连接。 */
    double 周向(double x) {
        double pos=起始()+Math.clamp((x-左)/单宽,0,面数);
        double sector=Math.floor(pos+.5);
        return sector/面数+Math.asin((pos-sector)*单宽/半径())/Math.TAU;
    }

    /** 画稿按原方位投影，再将整幅画平移到当前窗口。 */
    double 横坐标(double u) {
        double sector=Math.floor(u*面数+.5);
        double offset=(sector-起始())*单宽+半径()*Math.sin((u-sector/面数)*Math.TAU);
        return 左+offset-周宽()*Math.floor(offset/周宽());
    }

    /** 外沿小范围内渐进转动，离开边缘即停，画笔不需要回到另一端。 */
    double 转速(double x) {
        double margin=单宽*.08;
        double depth=Math.max(左-x,x-右());
        double gain=Math.clamp((depth+margin)/(margin*2),0,1);
        return Math.copySign(gain*gain*.5,x-(左+右())*.5);
    }
}
