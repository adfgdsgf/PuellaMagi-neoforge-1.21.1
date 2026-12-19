package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.光幕作品;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布.微元;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import net.minecraft.core.BlockPos;
import it.unimi.dsi.fastutil.ints.IntArrays;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.client.surface.立体投影;
import static java.lang.Math.*;

/** 只在作品分布改变时采样。用同一扩散核在稀疏网格累加，重叠再多也不用两两查询。 */
final class 雾光浓度 {
    private static final double 间距=魔力分布.扩散半径/2;
    static final float 基准=初始平均();
    private final Long2DoubleOpenHashMap 密度=new Long2DoubleOpenHashMap();
    private 魔力分布 上次;
    private float[] 局部=new float[0];
    private 魔力分布 上次投影;
    private Vec3 视点;
    private int[] 顺序=new int[0];
    private double[] 深度=new double[0];
    private 微元[] 列=new 微元[0];

    int 从后往前(int 序) {return 顺序[顺序.length-1-序];}

    // 光路重叠只分摊像素的曝光量，不能把视线上的多层当成物理上的高浓度。
    void 沿视线(魔力分布 图,立体投影 空间) {
        var 眼=空间.观察点();
        if(上次投影==图 && 视点.distanceToSqr(眼)<.04) return;
        视点=眼;
        上次投影=图;
        int n=图.各份().size();
        if(顺序.length!=n) {
            顺序=new int[n];
            深度=new double[n];
            列=new 微元[n];
            局部=new float[n];
        }
        for(int i=0;i<n;i++) {
            顺序[i]=i;
            var v=图.各份().get(i);
            if(v.所属()==魔力分布.参照.自身) {
                列[i]=null;
                深度[i]=Double.NEGATIVE_INFINITY;
                continue;
            }
            var p=空间.投影(v.点());
            深度[i]=p.z;
            列[i]=v.移至(new Vec3(p.x,p.y,0));
        }
        IntArrays.quickSort(顺序,(a,b)->Double.compare(深度[b],深度[a]));
        密度.clear();
        // 只有前方及同一层内的雾会遮光，后面的厚雾不会冲淡最前面的一笔。
        int j=0;
        for(int i:顺序) {
            if(列[i]==null) break;
            while(j<n && 深度[顺序[j]]>=深度[i]-魔力分布.扩散半径) 累加(列[顺序[j++]],true);
            局部[i]=(float)插值(列[i]);
        }
    }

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
        for(var v:点) 累加(v,false);
        for(int i=0;i<点.size();i++) 局部[i]=(float)插值(点.get(i));
        上次=图;
    }

    // 两幕使用各自的局部坐标。同一参照内，无论分组与否，重叠处都要叠加。
    private static long 格(微元 v,int x,int y,int z) {
        return (BlockPos.asLong(x,y,z)<<1) | v.所属().ordinal();
    }

    private void 累加(微元 v,boolean 投影) {
        var p=v.点();
        int x=(int)floor(p.x/间距),y=(int)floor(p.y/间距),z=(int)floor(p.z/间距);
        // 沿视线叠光已投到同一平面，插值仅用到 z=0 的切片。
        int 底=投影?0:z-1,顶=投影?0:z+2;
        for(int i=x-1;i<=x+2;i++) for(int j=y-1;j<=y+2;j++) for(int k=底;k<=顶;k++) {
            double 核=v.覆盖(p.distanceToSqr(i*间距,j*间距,k*间距));
            if(核>0) 密度.addTo(格(v,i,j,k),核*v.份额());
        }
    }

    private double 插值(微元 v) {
        var p=v.点();
        double x=p.x/间距,y=p.y/间距,z=p.z/间距;
        int a=(int)floor(x),b=(int)floor(y),c=(int)floor(z);
        double 值=0;
        for(int i=a;i<=a+1;i++) for(int j=b;j<=b+1;j++) for(int k=c;k<=ceil(z);k++)
            值+=密度.get(格(v,i,j,k))*(1-abs(x-i))*(1-abs(y-j))*(1-abs(z-k));
        return max(v.份额(),值);
    }
}
