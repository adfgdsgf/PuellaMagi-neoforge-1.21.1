package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.foundation.client.surface.编辑空间;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;
import java.util.function.IntPredicate;
import java.util.BitSet;
import it.unimi.dsi.fastutil.ints.IntArrays;
import java.util.function.DoubleUnaryOperator;
import static java.lang.Math.*;

/** 在落笔的这一帧锁定笔圈穿过的各层。聚散与沿路径塑造都从这里取样。 */
final class 投影选区 implements IntPredicate {
    private final double[] 径比;
    private final Vec3[] 投影;
    final double 半径;
    final double 完整度;
    final Vec3 重心;
    final 操作表面.笔圈 圈;
    final boolean 全选;

    投影选区(魔力分布 原,int 组,编辑空间 空间,Vec3 指针,DoubleUnaryOperator 确定半径) {
        this(原,组,空间,指针,指针,确定半径);
    }

    private 投影选区(魔力分布 原,int 组,编辑空间 空间,Vec3 指针,Vec3 止,DoubleUnaryOperator 确定半径) {
        var 面=空间.表面();
        投影=new Vec3[原.各份().size()];
        double 外沿=0;
        boolean 全=true;
        for(int i=组;i<投影.length;i++) {
            var v=原.各份().get(i);
            if(v.组()!=组) continue;
            var q=空间.可触投影(v.点(),魔力分布.扩散半径);
            if(q==null) {全=false;continue;}
            投影[i]=q;
            外沿=max(外沿,hypot(q.x-指针.x,q.y-指针.y)+魔力分布.扩散半径*面.透视(q.z));
        }
        半径=确定半径.applyAsDouble(外沿/面.透视(指针.z));
        圈=面.取圈(指针,半径);
        径比=new double[投影.length];
        java.util.Arrays.fill(径比,1);
        Vec3 和=Vec3.ZERO;
        double 总量=0,余量=全?1:0;
        var 线=止.subtract(指针).multiply(1,1,0);
        double 长方=线.lengthSqr();
        for(int i=组;i<投影.length;i++) {
            var 屏=投影[i];
            if(屏==null) continue;
            var v=原.各份().get(i);
            var 局部=圈;
            if(长方>0) {
                double t=clamp(屏.subtract(指针).dot(线)/长方,0,1);
                局部=面.取圈(指针.lerp(止,t),半径);
            }
            double 比=局部.相对距离(屏);
            if(比>=1) {余量=0;全=false;continue;}
            径比[i]=比;
            和=和.add(v.点().scale(v.份额()));
            总量+=v.份额();
            double 核径=魔力分布.扩散半径*面.透视(屏.z);
            余量=min(余量,局部.半径()*(1-比)/核径);
        }
        // 圈缘越过最后一层雾核时，局部衰减平滑退到整团等比收放。
        完整度=面.附着()?0:余量*余量*(3-2*余量);
        重心=总量>0?和.scale(1/总量):null;
        全选=全;
    }

    /** 保形沿可见轮廓刷过同一层的全部厚度。两个扩散核之间有空隙时，笔刷不穿到下一层。 */
    static BitSet 刷过(魔力分布 图,int 组,编辑空间 空间,Vec3 从,Vec3 到,雾团画笔 笔) {
        var 区=new 投影选区(图,组,空间,从,到,外沿->笔.半径());
        var 点=new int[区.投影.length];
        int n=0;
        for(int i=组;i<点.length;i++) if(区.test(i)) 点[n++]=i;
        IntArrays.quickSort(点,0,n,(a,b)->Double.compare(区.投影[a].z,区.投影[b].z));
        var 选中=new BitSet();
        double 跨度=2*魔力分布.扩散半径;
        for(int i=0;i<n;) {
            int 首=i++;
            double 后=区.投影[点[首]].z,前=后;
            while(i<n && 区.投影[点[i]].z-前<=跨度) 前=区.投影[点[i++]].z;
            if(后<=max(从.z,到.z)+魔力分布.扩散半径 && 前>=min(从.z,到.z)-魔力分布.扩散半径)
                for(int j=首;j<i;j++) 选中.set(点[j]);
        }
        return 选中;
    }

    Vec3 投影(int i) {return 投影[i];}
    @Override public boolean test(int i) {return 径比[i]<1;}
    double 距离比(int i) {return 径比[i];}
    double 影响(int i) {return 雾团画笔.衰减(径比[i]*径比[i]);}
}
