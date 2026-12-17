package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 折线上的里程和原始边坐标。供裁切、回收和接触采样共用，不用两端的直线距离代替线长。 */
public final class 弧长路径 {
    private final List<Vec3> 点;
    private final double[] 累计;

    public 弧长路径(List<Vec3> points) {
        if (points.size()<2) throw new IllegalArgumentException("Path requires two endpoints");
        点 = List.copyOf(points);
        累计 = new double[点.size()];
        for (int i=1; i<点.size(); i++) 累计[i]=累计[i-1]+点.get(i-1).distanceTo(点.get(i));
    }

    public double 长度() { return 累计[累计.length-1]; }

    public double 里程(int index) { return 累计[index]; }

    /** 整数部分为起点序号，小数部分为边内插值。 */
    public double 坐标(double distance) {
        if (distance<=0) return 0;
        if (distance>=长度()) return 点.size()-1;
        int index=Arrays.binarySearch(累计,distance);
        if (index>=0) return index;
        int next=-index-1;
        return next-1+(distance-累计[next-1])/(累计[next]-累计[next-1]);
    }

    public Vec3 位置(double distance) { return 取点(坐标(distance)); }

    private Vec3 取点(double position) {
        int i=(int)position;
        return i==position ? 点.get(i) : 点.get(i).lerp(点.get(i+1),position-i);
    }

    public List<Vec3> 截取(double start,double end) {
        double a=坐标(start), b=坐标(end);
        if (b<a) return 截取(end,start).reversed();
        if (a==b) return List.of(取点(a));
        var result=new ArrayList<Vec3>();
        result.add(取点(a));
        for (int i=(int)a+1; i<b; i++) result.add(点.get(i));
        result.add(取点(b));
        return List.copyOf(result);
    }
}
