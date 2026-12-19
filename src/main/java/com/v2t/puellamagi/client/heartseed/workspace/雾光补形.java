package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.geometry.球组;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** 只分配显影。回聚时原处的散光衰减，新的光从供能端流入，不在两处之间倒放形变。 */
final class 雾光补形 {
    private static final double 淡出率=.65;
    private record 散光(Vec3 位置,double 径,double 份额,double 起刻) {
        double 余量(double 时) {return 份额*exp(-max(0,时-起刻)*淡出率);}
    }
    private 散光[] 残留=new 散光[0];

    /** 光量只取这一步真正恢复的部分。稳态压力与毫厘波动不能反复发出整团光。 */
    static double 补入(double 上次,double 当前) {
        double 减少=max(0,上次-当前);
        return 上次>0?减少*(减少/上次):0;
    }

    void 取样(Vec3 原点,球组 前形,double[] 上次,double[] 现在,double 时) {
        if(残留.length!=现在.length) 残留=new 散光[现在.length];
        for(int i=0;i<现在.length;i++) {
            var 旧=残留[i];
            double 余=旧==null?0:旧.余量(时);
            double 新=补入(上次[i],现在[i]);
            if(余+新<1./255) {残留[i]=null;continue;}
            if(新<1./255) continue;
            var 原=前形.各球().get(i);
            var 出处=旧==null || 余<1./255 ? 原点.add(原.偏移()) : 旧.位置();
            残留[i]=new 散光(出处,原.半径(),min(1,新+余),时);
        }
    }

    /** 余光与新光只参与显影，光量随时间衰减，不依赖下一次碰撞是否发生。 */
    double 绘制(工坊光绘.云 云,int i,Vec3 源,Vec3 新处,double 径,double 时,
              double 亮,雾光浓度.显影 影) {
        var 旧=残留[i];
        if(旧==null) return 1;
        double 剩=旧.余量(时);
        if(剩<1./255) return 1;
        double 散=剩/旧.份额;
        double 生=1-散;
        double 强度=亮*影.贡献()*旧.份额;
        // 残雾锁在接触处，变淡时只扩散外晕。
        if(散>.01) 云.落点(旧.位置,旧.径*.26,旧.径*(2.5-散),0,强度*散*.92,影.面密度());
        if(生>0 && 生<1) {
            double 进度=生*生*(3-2*生);
            var 目标=源.lerp(新处,进度);
            double 光=强度*4*生*散;
            云.落点(目标,径*.49,径*1.24,0,光*1.75,影.面密度());
            云.落点(源.lerp(目标,.75),径*.25,径*.95,0,光*.72,影.面密度());
        }
        return 1-剩;
    }
}
