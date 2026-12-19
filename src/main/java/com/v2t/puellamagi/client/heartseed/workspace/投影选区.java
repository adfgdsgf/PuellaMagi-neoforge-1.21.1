package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.foundation.client.surface.编辑空间;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;
import java.util.function.IntPredicate;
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
        for(int i=组;i<投影.length;i++) {
            var 屏=投影[i];
            if(屏==null) continue;
            var v=原.各份().get(i);
            double 比=圈.相对距离(屏);
            if(比>=1) {余量=0;全=false;continue;}
            径比[i]=比;
            和=和.add(v.点().scale(v.份额()));
            总量+=v.份额();
            double 核径=魔力分布.扩散半径*面.透视(屏.z);
            余量=min(余量,圈.半径()*(1-比)/核径);
        }
        // 圈缘越过最后一层雾核时，局部衰减平滑退到整团等比收放。
        完整度=面.附着()?0:余量*余量*(3-2*余量);
        重心=总量>0?和.scale(1/总量):null;
        全选=全;
    }

    Vec3 投影(int i) {return 投影[i];}
    @Override public boolean test(int i) {return 径比[i]<1;}
    double 距离比(int i) {return 径比[i];}
    double 影响(int i) {return 雾团画笔.衰减(径比[i]*径比[i]);}
}
