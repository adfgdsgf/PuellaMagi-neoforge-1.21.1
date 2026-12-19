package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.foundation.geometry.邻域网格;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;

/** 笔触只记录选区。每个位置取本笔扫过的最大影响，停留、帧数和往返不重复计入。 */
final class 局部笔触 {
    private final 魔力分布 原;
    private final int 组;
    private final 操作表面 面;
    private final 雾团画笔 笔;
    private final 邻域网格 邻域=new 邻域网格(魔力分布.扩散半径);
    private final double[] 影响;
    private boolean 变动;

    局部笔触(魔力分布 原,int 组,操作表面 面,雾团画笔 笔) {
        this.原=原;
        this.组=组;
        this.面=面;
        this.笔=笔;
        影响=new double[原.各份().size()];
        for(int i=组;i<影响.length;i++) {
            var v=原.各份().get(i);
            if(v.组()==组) 邻域.加入(v.点(),i);
        }
    }

    boolean 扫过(Vec3 起,Vec3 止) {
        变动=false;
        笔.扫过(起,止,this::取样);
        return 变动;
    }

    private void 取样(Vec3 点,double 力度) {
        var 落=面.落点(点,0);
        if(落==null) return;
        邻域.遍历附近(落,i->{
            if(影响[i]>=力度) return;
            // 即使雾心在轮廓后面，也只加工实际抵达当前可见表面的那部分。
            double 值=力度*原.各份().get(i).覆盖(落);
            if(值>影响[i]) {
                影响[i]=值;
                变动=true;
            }
        });
    }

    /** 对同一笔迹反向加工可恢复原比例，整组仍由同一份供给分摊。 */
    魔力分布 聚散(double 程度) {
        return 程度==0?原:原.调配(组,i->Math.pow(2,程度*影响[i]));
    }
}
