package com.v2t.puellamagi.system.heartseed.workspace;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力分布.*;
import static java.lang.Math.*;

/** 放开后的平衡位置。只搬运空间中的自由雾，份额、定形和模型覆盖不参与重分配。 */
public final class 雾团回形 {
    private 雾团回形() {}

    private static final class 团 {
        final List<Integer> 序号=new ArrayList<>();
        double 总量,自由量;
        Vec3 重心=Vec3.ZERO;
        boolean 保留轮廓=true;
        final List<Integer> 定形点=new ArrayList<>();

        void 纳入(int i,微元 v,List<微元> 原) {
            总量+=v.份额();
            // 成员改变后旧轮廓可能只剩一圈外壳，此时按剩余份额重建自由部分。
            保留轮廓&=i<原.size() && 原.get(i).组()==v.组() && 原.get(i).所属()==v.所属()
                    && 原.get(i).定形()==v.定形();
            if(v.定形()) {定形点.add(i);return;}
            序号.add(i);
            自由量+=v.份额();
            重心=重心.add(v.点().scale(v.份额()));
        }

        double 自由半径() {return 初生半径*sqrt(自由量/份数);}
        // 连一个自然扩散区也撑不满的独立雾团随主团回流。局部定形视为明确保留。
        boolean 零散() {return 定形点.isEmpty() && 自由半径()<扩散半径;}

        void 回到定形处(List<微元> 新) {
            if(定形点.isEmpty() || 自由量==0 || 自由半径()>=扩散半径) return;
            var 中=重心.scale(1/自由量);
            var 附近=定形点.stream().map(i->新.get(i).点())
                    .min(java.util.Comparator.comparingDouble(中::distanceToSqr)).orElseThrow();
            for(int i:序号) {
                var v=新.get(i);
                if(v.覆盖(附近)==0) 新.set(i,v.移至(附近));
            }
        }

        void 回圆(List<微元> 原,List<微元> 新) {
            if(序号.size()<2) return;
            // 沿用之前的平衡轮廓，主动聚散产生的疏密不因牵拉而消失。
            Vec3 原重心=Vec3.ZERO;
            double 左=Double.POSITIVE_INFINITY,右=Double.NEGATIVE_INFINITY,上=左,下=右;
            int k=0;
            for(int i:序号) {
                var v=新.get(i);
                var p=保留轮廓?原.get(i).点():自由点(k++,序号.size(),自由半径());
                原重心=原重心.add(p.scale(v.份额()));
                左=min(左,p.x);右=max(右,p.x);上=min(上,p.y);下=max(下,p.y);
                新.set(i,v.移至(p));
            }
            // 整体让开画板边界，不把每个落点分别挤到同一条直线上。
            var 移=重心.subtract(原重心).scale(1/自由量);
            double x=max(-塑造半宽-左,min(移.x,塑造半宽-右));
            double y=max(-塑造半高-上,min(移.y,塑造半高-下));
            for(int i:序号) {
                var v=新.get(i);
                新.set(i,v.移至(v.点().add(x,y,0)));
            }
        }
    }

    /** 一次收笔只规划一次。整团主动切开后各自独立，小碎片直到抵达时才改变归属。 */
    public static 魔力分布 放开(魔力分布 稳态,魔力分布 当前,int 塑形组) {
        return 放开(稳态,当前,塑形组,null);
    }

    static 魔力分布 放开(魔力分布 稳态,魔力分布 当前,int 塑形组,魔力分布 起笔) {
        var 点=当前.各份();
        var 各团=new LinkedHashMap<Integer,团>();
        for(int i=0;i<点.size();i++) {
            var v=点.get(i);
            if(v.所属()==参照.空间) 各团.computeIfAbsent(v.组(),k->new 团()).纳入(i,v,稳态.各份());
        }
        if(各团.isEmpty()) return 当前;
        var 新=new ArrayList<>(点);
        for(var e:各团.entrySet()) {
            var 团=e.getValue();
            if(e.getKey()==塑形组) 团.回圆(稳态.各份(),新);
            else if(起笔!=null && 团.保留轮廓) 续接(团,起笔.各份(),稳态.各份(),新);
            团.回到定形处(新);
        }
        汇合(各团,新);
        if(新.equals(点)) return 当前;
        var 终=new 魔力分布(新);
        return 终.有效()?终:当前;
    }

    /** 其他团仍有未走完的位移。中途聚散时，把本次笔触的改变一同带到终点。 */
    private static void 续接(团 团,List<微元> 起笔,List<微元> 原,List<微元> 新) {
        for(int i:团.序号) {
            var v=新.get(i);
            var 差=原.get(i).点().subtract(起笔.get(i).点());
            if(差.lengthSqr()==0) continue;
            var p=v.点().add(差);
            新.set(i,v.移至(new Vec3(clamp(p.x,-塑造半宽,塑造半宽),clamp(p.y,-塑造半高,塑造半高),0)));
        }
    }

    private static void 汇合(LinkedHashMap<Integer,团> 各团,List<微元> 新) {
        if(各团.size()<2) return;
        var 主=各团.entrySet().stream().max(java.util.Comparator.comparingDouble(e->e.getValue().总量)).orElseThrow();
        int 归入=主.getKey();
        var 主团=主.getValue();
        var 落点=主团.序号.isEmpty()?主团.定形点:主团.序号;
        int k=0;
        for(var e:各团.entrySet()) {
            var 碎=e.getValue();
            if(碎==主团 || !碎.零散()) continue;
            归入=min(归入,e.getKey());
            for(int i:碎.序号) {
                var v=新.get(i);
                // 以主团实际分布接住残雾，避免主团因零星残片重排或远移。
                var p=新.get(落点.get(k++%落点.size())).点();
                新.set(i,new 微元(主.getKey(),v.所属(),p,false,v.份额()));
            }
        }
        if(归入!=主.getKey()) {
            for(int i=归入;i<新.size();i++) {
                var v=新.get(i);
                if(v.组()==主.getKey()) 新.set(i,new 微元(归入,v.所属(),v.点(),v.定形(),v.份额()));
            }
        }
    }
}
