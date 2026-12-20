package com.v2t.puellamagi.client.heartseed.workspace;

import java.util.ArrayList;
import static java.lang.Math.*;

/** 只记录受压增量。沿未受压的路径传播，以半径为长度单位，和碰撞离散精度无关。 */
final class 星纱余波 {
    private record 波(double 源,double 时,double 幅) {}
    private final ArrayList<波> 波列=new ArrayList<>();

    void 更新(double[] 前,double[] 今,double 展长,double 刻) {
        if(前==null || 前.length!=今.length) {波列.clear();return;}
        double 最大=0;
        int 源=0;
        for(int i=0;i<今.length;i++) {
            double 变化=sqrt(今[i])-sqrt(前[i]);
            if(变化>最大) {最大=变化;源=i;}
        }
        if(最大>.002) 激起(展长*源/max(1,今.length-1),刻,min(1,最大*4));
    }

    void 激起(double 源,double 刻,double 幅) {
        波列.add(new 波(源,刻,幅));
    }

    void 清理(double 刻) {
        if(!波列.isEmpty()) 波列.removeIf(b->刻-b.时>=20);
    }

    float 强度(double 横,double 刻) {
        double 总=0;
        for(var 波:波列) {
            double 龄=刻-波.时;
            if(龄<0 || 龄>=20) continue;
            double 距=abs(横-波.源)-龄*.7;
            总+=波.幅*exp(-龄*.17-距*距*.36);
        }
        return (float)min(1,总);
    }
}
