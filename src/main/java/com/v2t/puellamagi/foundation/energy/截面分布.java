package com.v2t.puellamagi.foundation.energy;

import com.v2t.puellamagi.foundation.geometry.球组;
import java.util.ArrayList;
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
            if(比>0) 核[i]=原始.保留(比).展至(球.get(i).半径()*Math.sqrt(3));
        }
        var 结果=new ArrayList<样本>(n);
        for(int i=0;i<n;i++) {
            var 位置=球.get(i).偏移();
            double 总=0;
            for(int j=0;j<n;j++) if(核[j]!=null)
                总+=核[j].局部面密度(位置.distanceToSqr(球.get(j).偏移()));
            结果.add(new 样本(核[i]==null?0:核[i].局部面密度(0),总));
        }
        return List.copyOf(结果);
    }
}
