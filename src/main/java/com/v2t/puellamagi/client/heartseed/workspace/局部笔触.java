package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;

/** 笔触只记录选区。每个位置取本笔扫过的最大影响，停留、帧数和往返不重复计入。 */
final class 局部笔触 {
    private final 魔力分布 原;
    private final int 组;
    private final 操作表面 面;
    private final 雾团画笔 笔;
    private final double[] 影响;

    局部笔触(魔力分布 原,int 组,操作表面 面,雾团画笔 笔) {
        this.原=原;
        this.组=组;
        this.面=面;
        this.笔=笔;
        影响=new double[原.各份().size()];
    }

    /** 以可见落点到笔迹的距离划定选区。显影用的扩散半径不会扩大选区。 */
    boolean 扫过(Vec3 起,Vec3 止) {
        boolean 变动=false;
        var 段=new 雾团画笔.笔段(起,止);
        for(int i=组;i<影响.length;i++) {
            var v=原.各份().get(i);
            if(v.组()!=组) continue;
            var 投=面.投影(v.点());
            double 力度=笔.带动(段.距离平方(投.x,投.y));
            if(力度<=影响[i] || !面.可见(投)) continue;
            var 表层=面.落点(投,0);
            if(表层==null || v.覆盖(表层)<=0) continue;
            影响[i]=力度;
            变动=true;
        }
        return 变动;
    }

    boolean 选中(int i) {return 影响[i]>0;}

    魔力分布 聚散(double 程度) {
        return 原.渐变(组,i->影响[i],程度);
    }
}
