package com.v2t.puellamagi.system.heartseed.workspace;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

import static com.v2t.puellamagi.system.heartseed.workspace.魔力分布.*;
import static java.lang.Math.*;

/** 平衡态由自由雾的总量和位置决定。定形部分保留实际落点与份额，模型上的雾由表面约束。 */
public final class 雾团回形 {
    private 雾团回形() {}

    private static final class 团 {
        final List<Integer> 自由点号=new ArrayList<>();
        final List<Integer> 定形点号=new ArrayList<>();
        double 总量,自由量;
        Vec3 加权和=Vec3.ZERO;

        void 纳入(int i,微元 v) {
            总量+=v.份额();
            if(v.定形()) {
                定形点号.add(i);
                return;
            }
            自由点号.add(i);
            自由量+=v.份额();
            加权和=加权和.add(v.点().scale(v.份额()));
        }

        double 自由半径() {return 初生半径*cbrt(自由量/份数);}
        // 碎雾的可见程度按投影面积估算，立体半径按体积求。
        boolean 微小() {return 初生半径*sqrt(自由量/份数)<扩散半径;}
        boolean 零散() {return 定形点号.isEmpty() && 微小();}

        void 回圆(List<微元> 新) {
            int n=自由点号.size();
            if(n==0) return;
            // 补偿求和，避免多次分摊、回团后舍入量累积。
            double 量=自由点号.stream().mapToDouble(i->新.get(i).份额()).sum();
            Vec3 中心=加权和.scale(1/量);
            if(!定形点号.isEmpty() && 微小()) {
                var 此处=中心;
                var 近=定形点号.stream().map(i->新.get(i).点())
                        .min(Comparator.comparingDouble(此处::distanceToSqr)).orElseThrow();
                if(近.distanceToSqr(中心)>扩散半径*扩散半径) 中心=近;
            }
            // 与初次引出的轮廓共用同一采样规则。采样数本身不改变魔力量或半径。
            double 半径=自由半径(),均量=量/n;
            Vec3 偏移和=Vec3.ZERO;
            double 左=Double.POSITIVE_INFINITY,右=Double.NEGATIVE_INFINITY,上=左,下=右;
            for(int k=0;k<n;k++) {
                int i=自由点号.get(k);
                var v=新.get(i);
                var p=自由点(k,n,半径);
                偏移和=偏移和.add(p);
                左=min(左,p.x);右=max(右,p.x);上=min(上,p.y);下=max(下,p.y);
                新.set(i,new 微元(v.组(),v.所属(),p,false,均量));
            }
            // 整体让开画板边界，避免把边缘压成一条直线。
            var 移=中心.subtract(偏移和.scale(1d/n));
            double x=clamp(移.x,-塑造半宽-左,塑造半宽-右);
            double y=clamp(移.y,-塑造半高-上,塑造半高-下);
            double 后=Double.NEGATIVE_INFINITY,前=Double.POSITIVE_INFINITY;
            for(int i:自由点号) {
                var p=新.get(i).点();
                double 深=sqrt(max(0,pow(空间半径-.02,2)-pow(p.x+x,2)-pow(p.y+y,2)));
                后=max(后,-深-p.z);前=min(前,深-p.z);
            }
            double z=clamp(移.z,后,前);
            for(int i:自由点号) {
                var v=新.get(i);
                新.set(i,v.移至(v.点().add(x,y,z)));
            }
        }
    }

    private static LinkedHashMap<Integer,团> 分团(List<微元> 点) {
        var 各团=new LinkedHashMap<Integer,团>();
        for(int i=0;i<点.size();i++) {
            var v=点.get(i);
            if(v.所属()==参照.空间) 各团.computeIfAbsent(v.组(),k->new 团()).纳入(i,v);
        }
        return 各团;
    }

    /** 只在收笔时求一次目标。自由雾无论怎样被改变，松手后都趋向同一自然分布。 */
    public static 魔力分布 放开(魔力分布 当前) {
        var 点=当前.各份();
        var 各团=分团(点);
        if(各团.isEmpty()) return 当前;
        var 新=new ArrayList<>(点);
        if(汇合(各团,新)) 各团=分团(新);
        for(var 团:各团.values()) 团.回圆(新);
        // 微小的传输舍入不产生新的回形过程。
        for(int i=0;i<点.size();i++) {
            var v=点.get(i);
            var 终=新.get(i);
            if(v.组()!=终.组() || v.笔迹()!=终.笔迹() || v.份额()!=终.份额() || !分布编解码.同一落点(v.点(),终.点()))
                return new 魔力分布(新);
        }
        return 当前;
    }

    private static boolean 汇合(LinkedHashMap<Integer,团> 各团,List<微元> 新) {
        if(各团.size()<2) return false;
        var 主=各团.entrySet().stream().max(Comparator.comparingDouble(e->e.getValue().总量)).orElseThrow();
        int 归入=主.getKey();
        boolean 变化=false;
        for(var e:各团.entrySet()) {
            if(e.getValue()==主.getValue() || !e.getValue().零散()) continue;
            归入=min(归入,e.getKey());
            变化=true;
        }
        if(!变化) return false;
        for(int i=归入;i<新.size();i++) {
            var v=新.get(i);
            if(v.所属()!=参照.空间 || v.组()==归入) continue;
            if(v.组()==主.getKey() || 各团.get(v.组()).零散())
                新.set(i,v.安放(归入,v.所属(),v.点()));
        }
        return true;
    }
}
