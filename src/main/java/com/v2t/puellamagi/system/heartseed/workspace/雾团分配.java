package com.v2t.puellamagi.system.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.魔力分布.微元;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.function.IntToDoubleFunction;
import java.util.stream.IntStream;

/** 形状决定落点，权重决定同一团内的相对浓淡。只在交付分布时折算为实际份额。 */
final class 雾团分配 {
    private 雾团分配() {}

    /** 为已有材料增加采样。每一份由同一个来源拆出，不改变保形与自由两部分各自的总量。 */
    static final class 细分 {
        private final List<微元> 各份;
        private final int[] 来源;
        private final int 追加数;
        private int 已放;

        细分(List<微元> 各份,int[] 来源,int 追加数) {
            this.各份=各份;
            this.来源=来源;
            this.追加数=追加数;
            var 子数=new int[来源.length];
            for(int k=0;k<追加数;k++) 子数[取源(k)]++;
            for(int j=0;j<子数.length;j++) {
                if(子数[j]==0) continue;
                int i=来源[j];
                var v=各份.get(i);
                各份.set(i,v.分得(v.份额()/(1+子数[j])));
            }
        }

        private int 取源(int k) {return (int)((k+.5)*来源.length/追加数);}

        void 放置(net.minecraft.world.phys.Vec3 点) {
            各份.add(各份.get(来源[取源(已放++)]).入笔(点));
        }
    }

    /** 只向本笔覆盖的来源借份额，背后的落点不参与分摊。 */
    static 魔力分布 铺开(魔力分布 原,int 组,List<微元> 点,IntPredicate 来源) {
        int 旧点数=原.各份().size();
        if(点.size()==旧点数) return 原;
        var 供给=IntStream.range(组,旧点数).filter(i->点.get(i).组()==组 && 来源.test(i))
                .mapToDouble(i->点.get(i).份额()).summaryStatistics();
        if(供给.getCount()==0) return 原;
        return 分配(new ArrayList<>(点),组,供给.getSum(),i->i>=旧点数 || 来源.test(i),
                i->i<旧点数?点.get(i).份额():供给.getAverage());
    }

    /** 分摊修正也按笔触的权重衰减。若对全选区统一乘一个系数，笔圈处会跳变。 */
    static 魔力分布 渐变(魔力分布 原,int 组,IntToDoubleFunction 影响,double 程度) {
        if(程度==0) return 原;
        var 点=原.各份();
        int[] 区=IntStream.range(组,点.size()).filter(i->点.get(i).组()==组 && 影响.applyAsDouble(i)>0).toArray();
        if(区.length<2) return 原;
        double 强=Math.copySign(Math.log1p(Math.abs(程度)),程度);
        double 偏=Double.POSITIVE_INFINITY,上界=Double.NEGATIVE_INFINITY;
        for(int i:区) {
            double 指数=强*影响.applyAsDouble(i);
            偏=Math.min(偏,指数);
            上界=Math.max(上界,指数);
        }
        if(偏==上界) return 原;
        // 找到使增减总量为零的公共偏移。由下界出发，残差单调减小。
        while(偏<上界) {
            double 差=0,斜率=0;
            for(int i:区) {
                double w=影响.applyAsDouble(i),量=点.get(i).份额();
                double 增量=量*Math.expm1(w*(强*w-偏));
                差+=增量;
                斜率+=w*(量+增量);
            }
            double 下个=偏+差/斜率;
            if(!(下个>偏)) break;
            偏=Math.min(下个,上界);
        }
        double 平衡=偏;
        return 调整(原,组,i->影响.applyAsDouble(i)>0,i->{
            double w=影响.applyAsDouble(i);
            return Math.exp(w*(强*w-平衡));
        });
    }

    static 魔力分布 调整(魔力分布 原,int 组,IntPredicate 选中,IntToDoubleFunction 倍率) {
        var 点=原.各份();
        double 总额=IntStream.range(组,点.size()).filter(i->点.get(i).组()==组 && 选中.test(i))
                .mapToDouble(i->点.get(i).份额()).sum();
        if(总额==0) return 原;
        return 分配(new ArrayList<>(点),组,总额,选中,i->点.get(i).份额()*倍率.applyAsDouble(i));
    }

    private static 魔力分布 分配(List<微元> 点,int 组,double 总额,IntPredicate 选中,IntToDoubleFunction 取权重) {
        double[] 权重=new double[点.size()];
        int 主=组;
        for(int i=组;i<点.size();i++) {
            if(点.get(i).组()!=组 || !选中.test(i)) continue;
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
        double 实际=IntStream.range(组,点.size()).filter(i->权重[i]>0).mapToDouble(i->点.get(i).份额()).sum();
        var 首=点.get(主);
        if(实际!=总额) 点.set(主,首.分得(首.份额()+(总额-实际)));
        return new 魔力分布(点);
    }
}
