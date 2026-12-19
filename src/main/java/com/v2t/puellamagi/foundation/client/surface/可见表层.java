package com.v2t.puellamagi.foundation.client.surface;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import net.minecraft.world.phys.Vec3;
import java.util.BitSet;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import static java.lang.Math.*;

/** 起笔时的可见层。用物体自身的采样尺度比较遮挡，放大笔刷只扩大选区，不增加穿透深度。 */
public final class 可见表层 implements IntPredicate {
    private final BitSet 可见,前侧;
    private final double 前沿,中面;
    private 可见表层(BitSet 可见,BitSet 前侧,double 前沿,double 中面) {
        this.可见=可见;this.前侧=前侧;this.前沿=前沿;this.中面=中面;
    }
    /** 空白起笔只借前半部的表层。侧面露出的后排仍能被直接点选。 */
    public boolean 前侧(int i) {return 前侧.get(i);}
    public IntPredicate 接触(Vec3 笔尖) {
        return 笔尖.z>=中面?this::前侧:this;
    }
    @Override public boolean test(int i) {return 可见.get(i);}

    public static 可见表层 无遮挡(int 数量) {
        var 全部=new BitSet(数量);
        全部.set(0,数量);
        return new 可见表层(全部,全部,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY);
    }

    /** 在空处起笔时先接住靠近观察者的一面，之后沿用握持的深度。 */
    public Vec3 起笔(Vec3 点) {
        return Double.isFinite(前沿)?new Vec3(点.x,点.y,前沿):点;
    }

    static 可见表层 投影(立体投影 面,int 数量,IntFunction<Vec3> 读取,double 半径) {
        var 点=new Vec3[数量];
        var 深度=new Long2DoubleOpenHashMap();
        深度.defaultReturnValue(Double.NEGATIVE_INFINITY);
        double 前沿=Double.NEGATIVE_INFINITY,后沿=Double.POSITIVE_INFINITY;
        for(int i=0;i<数量;i++) {
            var p=读取.apply(i);
            if(p==null) continue;
            var q=面.投影(p);
            if(!面.可见(q)) continue;
            前沿=max(前沿,q.z);
            后沿=min(后沿,q.z);
            点[i]=q;
            long 格=格(q,半径);
            if(q.z>深度.get(格)) 深度.put(格,q.z);
        }
        var 可见=new BitSet(数量);
        var 前侧=new BitSet(数量);
        for(int i=0;i<数量;i++) {
            var q=点[i];
            if(q==null || 深度.get(格(q,半径))-q.z>=半径) continue;
            可见.set(i);
            if(q.z>=(前沿+后沿)*.5) 前侧.set(i);
        }
        return new 可见表层(可见,前侧,前沿,(前沿+后沿)*.5);
    }

    private static long 格(Vec3 p,double 边) {
        return (round(p.x/边)<<32) | (round(p.y/边)&0xffffffffL);
    }
}
