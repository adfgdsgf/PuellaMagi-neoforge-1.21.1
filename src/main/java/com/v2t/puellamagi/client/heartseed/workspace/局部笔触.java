package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.foundation.client.surface.编辑空间;
import com.v2t.puellamagi.foundation.client.surface.可见表层;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;

/** 笔触只记录选区。每个位置取本笔扫过的最大影响，停留、帧数和往返不重复计入。 */
final class 局部笔触 {
    private final 魔力分布 原;
    private final int 组;
    private final 编辑空间 空间;
    private final 雾团画笔 笔;
    private final double[] 影响;

    局部笔触(魔力分布 原,int 组,操作表面 面,雾团画笔 笔) {
        this.原=原;
        this.组=组;
        this.空间=面.操作();
        this.笔=笔;
        影响=new double[原.各份().size()];
    }

    static 可见表层 表层(魔力分布 原,int 组,编辑空间 空间) {
        var 点=原.各份();
        return 空间.表层(点.size(),i->点.get(i).组()==组?点.get(i).点():null,魔力分布.扩散半径);
    }

    /** 以可见落点到笔迹的距离划定选区。显影用的扩散半径不会扩大选区。 */
    boolean 扫过(Vec3 起,Vec3 止) {return 扫过(起,止,i->true);}
    boolean 轻扫(Vec3 起,Vec3 止) {return 扫过(起,止,表层(原,组,空间).接触(起));}

    private boolean 扫过(Vec3 起,Vec3 止,java.util.function.IntPredicate 可用) {
        boolean 变动=false;
        var a=空间.笔尖(起);var b=空间.笔尖(止);
        for(int i=组;i<影响.length;i++) {
            var v=原.各份().get(i);
            if(v.组()!=组 || !可用.test(i)) continue;
            double 力度=笔.带动(编辑空间.线距平方(空间.工作点(v.点()),a,b));
            if(力度<=影响[i] || 空间.可触投影(v.点(),魔力分布.扩散半径)==null) continue;
            影响[i]=力度;
            变动=true;
        }
        return 变动;
    }

    /** 起笔时捕获受影响的落点。沿深度拖动也不会扫进后面的其他层。 */
    java.util.function.Function<Vec3,魔力分布> 牵起(Vec3 起) {
        轻扫(起,起);
        double 最大=java.util.Arrays.stream(影响).max().orElse(0);
        var 抓=空间.笔尖(起);
        return 终->{
            if(最大<=0) return 原;
            var 偏移=空间.笔尖(终).subtract(抓);
            return 原.逐点移动(组,this::选中,(i,p)->空间.放置(p.add(偏移.scale(影响[i]/最大))));
        };
    }

    boolean 选中(int i) {return 影响[i]>0;}

    魔力分布 聚散(double 程度) {
        return 原.渐变(组,i->影响[i],程度);
    }
}
