package com.v2t.puellamagi.system.heartseed.workspace;

import com.v2t.puellamagi.foundation.geometry.点群尺度;
import com.v2t.puellamagi.foundation.geometry.笔形;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.BitSet;
import java.util.function.UnaryOperator;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力分布.*;
import static java.lang.Math.*;

/** 一次空间塑形。落笔时从材料量出截面，之后只接收物体坐标的轨迹。 */
public final class 魔力塑形 {
    private final 魔力分布 原;
    private final int 组;
    private final boolean 接笔;
    private final BitSet 材料;
    private final int 取样数;
    private final 点群尺度 尺度=new 点群尺度();
    private final List<Vec3> 路径=new ArrayList<>();
    private final UnaryOperator<Vec3> 放置;
    private double 长;

    public 魔力塑形(魔力分布 原,int 组,BitSet 取用,boolean 接笔,Vec3 起点,UnaryOperator<Vec3> 放置) {
        this.原=原;
        this.组=组;
        this.放置=放置;
        材料=(BitSet)取用.clone();
        取样数=材料.cardinality();
        this.接笔=接笔;
        路径.add(起点);
        for(int i=材料.nextSetBit(0);i>=0;i=材料.nextSetBit(i+1)) {
            var v=原.各份().get(i);
            if(v.组()!=组 || v.笔迹()!=接笔) throw new IllegalArgumentException("笔触来源不一致");
            // 接画只测接头附近的雾。远处的分支不应撑大这里的截面。
            if(接笔 && v.点().distanceToSqr(起点)>4*扩散半径*扩散半径) continue;
            尺度.纳入(v.点(),v.份额());
        }
    }

    /** 接画只生成新位置。旧笔迹参与供给时仍保持原来的动态。 */
    public boolean 牵动(int i) {return i>=原.各份().size() || !接笔 && 材料.get(i);}

    public double 半径() {
        if(接笔) return 尺度.截面半径();
        // 等效球拉伸成带圆端的长条，横向按体积缩小。自然扩散尺度限定紧束雾芯的宽度。
        double r=尺度.球半径();
        double 截面=min(尺度.截面半径(),扩散半径);
        return r==0?0:min(截面,r*sqrt(4*r/(4*r+3*长)));
    }

    public boolean 延伸(Vec3 点) {
        double 段=路径.getLast().distanceTo(点);
        if(段<1e-6) return false;
        长+=段;
        路径.add(点);
        return true;
    }

    public 魔力分布 结果() {
        if(长<2 || 取样数==0) return 原;
        double 径=半径();
        // 细束的采样间隔随截面收窄，零宽中心线仍由雾核内的连续采样表现。
        double 间距=clamp(径,扩散半径/4,雾团铺展.间距);
        int 最少=(int)ceil(长/间距);
        int 数量=max(最少,接笔?(int)ceil(长*尺度.数量()/max(尺度.轴长(),扩散半径*2)):取样数);
        var 新=new ArrayList<>(原.各份());
        var 采样=new 笔形.沿程(路径,笔形.随行截面);
        // 位置采样可以细分，原有材料的保形状态和总量随每份一起传下去。
        int 移动数=接笔?0:取样数;
        int 追加数=数量-移动数;
        int[] 来源=材料.stream().toArray();
        for(int k=0;k<移动数;k++) {
            int i=来源[k];
            var 点=放置.apply(采样.取点(k,长*(k+.5)/数量,径));
            新.set(i,原.各份().get(i).入笔(点));
        }
        if(追加数>0) {
            var 分配=new 雾团分配.细分(新,来源,追加数);
            for(int k=移动数;k<数量;k++)
                分配.放置(放置.apply(采样.取点(k,长*(k+.5)/数量,径)));
        }
        return new 魔力分布(新);
    }
}
