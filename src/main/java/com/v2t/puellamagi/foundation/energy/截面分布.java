package com.v2t.puellamagi.foundation.energy;

import com.v2t.puellamagi.foundation.geometry.球组;
import java.util.List;

/** 按几何样本代表的份额分配同一份能量，在真实空间累加局部浓度。 */
public final class 截面分布 {
    private 截面分布() {}

    public record 样本(double 自身密度,double 局部密度) {}

    public static List<样本> 测量(球组 形,能量截面 原始) {
        var 球=形.各球();
        int n=球.size();
        var 核=new 能量截面[n];
        for(int i=0;i<n;i++) {
            // 抛物分布的峰值是平均值的三倍。核面积取三倍，使单点中心等于该球的面密度。
            double 比=形.占比(i);
            if(比>0) 核[i]=原始.保留(比).展至(Math.sqrt(3*球.get(i).横径()*球.get(i).半径()));
        }
        // 沿最长轴排序，只有核半径内的样本能贡献密度。结果仍按原始样本顺序返回。
        var 范围=形.范围(net.minecraft.world.phys.Vec3.ZERO);
        var 轴=net.minecraft.core.Direction.getNearest((float)范围.getXsize(),(float)范围.getYsize(),(float)范围.getZsize()).getAxis();
        var 序=new Integer[n];
        var 坐标=new double[n];
        double 宽=0;
        for(int i=0;i<n;i++) {
            序[i]=i;
            坐标[i]=球.get(i).偏移().get(轴);
            if(核[i]!=null) 宽=Math.max(宽,核[i].半径());
        }
        java.util.Arrays.sort(序,java.util.Comparator.comparingDouble(i->坐标[i]));
        var 结果=new 样本[n];
        int 左=0,右=0;
        for(int i:序) {
            while(坐标[i]-坐标[序[左]]>宽) 左++;
            while(右<n && 坐标[序[右]]-坐标[i]<=宽) 右++;
            var 位置=球.get(i).偏移();
            double 总=0;
            for(int k=左;k<右;k++) {
                int j=序[k];
                if(核[j]!=null) 总+=核[j].局部面密度(位置.distanceToSqr(球.get(j).偏移()));
            }
            结果[i]=new 样本(核[i]==null?0:核[i].局部面密度(0),总);
        }
        return List.of(结果);
    }
}
