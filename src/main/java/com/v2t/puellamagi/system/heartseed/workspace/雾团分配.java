package com.v2t.puellamagi.system.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.魔力分布.微元;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntToDoubleFunction;

/** 形状决定落点，权重决定同一团内的相对浓淡。只在交付分布时折算为实际份额。 */
final class 雾团分配 {
    private 雾团分配() {}

    static 魔力分布 铺开(魔力分布 原,int 组,List<微元> 点) {
        int 旧点数=原.各份().size();
        if(点.size()==旧点数) return 原;
        double 总额=原.份额(组);
        double 新点权重=总额/原.数量(组);
        return 分配(点,组,总额,i->i<旧点数?点.get(i).份额():新点权重).定形(组);
    }

    static 魔力分布 调整(魔力分布 原,int 组,IntToDoubleFunction 倍率) {
        var 点=原.各份();
        return 分配(new ArrayList<>(点),组,原.份额(组),i->点.get(i).份额()*倍率.applyAsDouble(i));
    }

    private static 魔力分布 分配(List<微元> 点,int 组,double 总额,IntToDoubleFunction 取权重) {
        double[] 权重=new double[点.size()];
        int 主=组;
        for(int i=组;i<点.size();i++) {
            if(点.get(i).组()!=组) continue;
            double 值=取权重.applyAsDouble(i);
            if(!(值>=0 && Double.isFinite(值))) throw new IllegalArgumentException("无效的分布权重");
            权重[i]=Math.max(Double.MIN_NORMAL,值);
            if(权重[i]>权重[主]) 主=i;
        }
        double 比例=总额/java.util.Arrays.stream(权重).sum();
        for(int i=组;i<点.size();i++) {
            if(权重[i]==0) continue;
            点.set(i,点.get(i).分得(Math.max(Double.MIN_VALUE,权重[i]*比例)));
        }
        // 舍入余量由份额最大的落点承接。切分后很薄的局部也能继续加工。
        double 实际=点.stream().filter(v->v.组()==组).mapToDouble(微元::份额).sum();
        var 首=点.get(主);
        if(实际!=总额) 点.set(主,首.分得(首.份额()+(总额-实际)));
        return new 魔力分布(点);
    }
}
