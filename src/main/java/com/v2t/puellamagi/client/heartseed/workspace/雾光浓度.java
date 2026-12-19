package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.光幕作品;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布.微元;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import net.minecraft.core.BlockPos;
import static java.lang.Math.*;

/** 只在作品分布改变时采样。用同一扩散核在稀疏网格累加，重叠再多也不用两两查询。 */
final class 雾光浓度 {
    private static final double 间距=魔力分布.扩散半径/2;
    static final float 基准=初始平均();
    private final Long2DoubleOpenHashMap 密度=new Long2DoubleOpenHashMap();
    private 魔力分布 上次;
    private float[] 局部=new float[0];

    private static float 初始平均() {
        var 图=光幕作品.初始.雾();
        var 场=new 雾光浓度();
        场.采样(图);
        double 合计=0;
        for(int i=0;i<图.各份().size();i++) 合计+=场.读取(i)*图.各份().get(i).占比();
        return (float)合计;
    }

    float 读取(int i) {return 局部[i];}

    void 采样(魔力分布 图) {
        if(图==上次) return;
        密度.clear();
        var 点=图.各份();
        if(局部.length<点.size()) 局部=new float[点.size()];
        for(var v:点) 累加(v);
        for(int i=0;i<点.size();i++) 局部[i]=(float)插值(点.get(i));
        上次=图;
    }

    // 两幕使用各自的局部坐标。同一参照内，无论分组与否，重叠处都要叠加。
    private static long 格(微元 v,int x,int y,int z) {
        return (BlockPos.asLong(x,y,z)<<1) | v.所属().ordinal();
    }

    private void 累加(微元 v) {
        var p=v.点();
        int x=(int)floor(p.x/间距),y=(int)floor(p.y/间距),z=(int)floor(p.z/间距);
        for(int i=x-1;i<=x+2;i++) for(int j=y-1;j<=y+2;j++) for(int k=z-1;k<=z+2;k++) {
            double 核=v.覆盖(p.distanceToSqr(i*间距,j*间距,k*间距));
            if(核>0) 密度.addTo(格(v,i,j,k),核*v.份额());
        }
    }

    private double 插值(微元 v) {
        var p=v.点();
        double x=p.x/间距,y=p.y/间距,z=p.z/间距;
        int a=(int)floor(x),b=(int)floor(y),c=(int)floor(z);
        double 值=0;
        for(int i=a;i<=a+1;i++) for(int j=b;j<=b+1;j++) for(int k=c;k<=c+1;k++)
            值+=密度.get(格(v,i,j,k))*(1-abs(x-i))*(1-abs(y-j))*(1-abs(z-k));
        return max(v.份额(),值);
    }
}
