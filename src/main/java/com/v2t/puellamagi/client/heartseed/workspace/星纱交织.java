package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.geometry.邻域网格;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.function.Consumer;

import static java.lang.Math.*;

/** 在同一视图的实际截面间寻找端部搭接。只生成光纹，不建立造物之间的操纵或供能关系。 */
final class 星纱交织 {
    record 截面(int 段,Vec3 中,double 横,double 竖,int 色,float 亮,Vec3 内向) {
        double 外径() {return max(横,竖);}
        double 间距比(截面 另) {
            var 差=中.subtract(另.中);
            double 宽=横+另.横,高=竖+另.竖;
            return 差.horizontalDistanceSqr()/(宽*宽)+差.y*差.y/(高*高);
        }
    }
    record 结(截面 甲,截面 乙) {
        Vec3 中() {return 甲.中.lerp(乙.中,.5);}
        double 径() {return min(甲.外径(),乙.外径());}
        Vec3 轴() {
            var 间隔=乙.中.subtract(甲.中);
            if(间隔.lengthSqr()>径()*径()*.04) return 间隔;
            var 向内=甲.内向.add(乙.内向);
            return 向内.lengthSqr()>1e-6?向内:甲.内向;
        }
    }

    private final ArrayList<截面> 各点=new ArrayList<>(),各端=new ArrayList<>();
    private double 最大径;

    void 加入(截面 点,boolean 端) {
        各点.add(点);
        if(端) 各端.add(点);
        最大径=max(最大径,点.外径());
    }

    void 遍历(Consumer<结> 绘制) {
        if(各端.isEmpty()) return;
        var 邻域=new 邻域网格(2*最大径+1e-6);
        for(int i=0;i<各点.size();i++) 邻域.加入(各点.get(i).中,i);
        var 已织=new 邻域网格(最大径);
        var 各结=new ArrayList<结>();
        for(var 端:各端) {
            // 一个端部接触多枚相邻截面时只取最深处，双向命中也只绣一次。
            var 最近=new 最近接触(端);
            邻域.遍历附近(端.中,i->最近.比较(各点.get(i)));
            if(最近.命中==null) continue;
            var 交=new 结(端,最近.命中);
            var 心=交.中();
            if(已织.附近存在(心,i->各结.get(i).中().distanceToSqr(心)<=交.径()*交.径())) continue;
            已织.加入(心,各结.size());
            各结.add(交);
            绘制.accept(交);
        }
    }

    private static final class 最近接触 {
        private final 截面 端;
        private 截面 命中;
        private double 距=1+1e-6;
        最近接触(截面 端) {this.端=端;}
        void 比较(截面 候选) {
            if(端.段==候选.段) return;
            double 值=端.间距比(候选);
            if(值<距) {距=值;命中=候选;}
        }
    }
}
