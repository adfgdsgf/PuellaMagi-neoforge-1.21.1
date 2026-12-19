package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.enhance.强化分配.部位;
import com.v2t.puellamagi.system.heartseed.enhance.强化状态;

/** 只过渡显影。连续改选时从正在显示的亮度接续，实际投入仍在服务端一次切换。 */
final class 强化过渡 {
    private static final double 时长=7;
    private static final 部位[] 各区=部位.values();
    private final double[] 起点=new double[各区.length];
    private 强化状态 当前=强化状态.关闭;
    private double 起时;

    void 转至(强化状态 目标,double 时) {
        if(目标.equals(当前)) return;
        for(var 区:各区) 起点[区.ordinal()]=强度(区,时);
        起时=时;
        当前=目标;
    }
    double 强度(部位 区,double 时) {
        double t=Math.clamp((时-起时)/时长,0.,1.);
        if(t==1) return 当前.强度(区);
        double a=起点[区.ordinal()];
        return a+(当前.强度(区)-a)*t*t*(3-2*t);
    }
    double 余辉(double 时) {return Math.exp(-Math.max(0,时-起时)/时长);}
    boolean 熄灭(double 时) {return 当前.投入()==0 && 时>=起时+时长;}
}
