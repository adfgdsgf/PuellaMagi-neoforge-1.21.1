package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.光幕作品;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布.微元;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import net.minecraft.core.BlockPos;
import com.v2t.puellamagi.foundation.geometry.点群尺度;
import com.v2t.puellamagi.foundation.geometry.球组;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrays;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.client.surface.立体投影;
import static java.lang.Math.*;

/** 只在作品分布改变时采样。用同一扩散核在稀疏网格累加，重叠再多也不用两两查询。 */
final class 雾光浓度 {
    /** 颜色由实空间面密度决定，同一局部的光学厚度按各份占比分摊。 */
    record 显影(float 面密度,double 贡献) {}

    static 显影 显影(double 份量,double 实际,double 叠光,double 光径比) {
        double 叠量=max(实际,叠光);
        return new 显影((float)(实际/(光径比*光径比)),叠量>0?份量/(叠量*光径比):0);
    }

    /** 用局部错位和厚度变化量度结构受扰，不把整团的平移和转向当成逸散。 */
    static double[] 扰动(球组 自由,球组 当前) {
        var 结果=new double[当前.各球().size()];
        for(int i=0;i<结果.length;i++) {
            var 原=自由.各球().get(i);
            var 现=当前.各球().get(i);
            double 差=原.半径()-现.半径();
            double 变形=现.偏移().distanceToSqr(原.偏移())+差*差;
            结果[i]=变形/(原.半径()*原.半径()+变形);
        }
        return 结果;
    }

    private static final double 间距=魔力分布.扩散半径/2;
    static final float 基准=初始平均();
    private final Long2DoubleOpenHashMap 密度=new Long2DoubleOpenHashMap();
    private 魔力分布 上次;
    private float[] 局部=new float[0];
    private float[] 尺度=new float[0];
    private final Long2ObjectOpenHashMap<点群尺度> 邻域=new Long2ObjectOpenHashMap<>();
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

    /** 从邻域横截面和沿轴间距量出显影半径。收细的材料不再带着一整片自由雾的外晕。 */
    float 光径比(int i) {return 尺度[i];}

    private static int 采样格(double 值) {return (int)round(值/间距);}
    private static long 采样格(Vec3 p) {return BlockPos.asLong(采样格(p.x),采样格(p.y),采样格(p.z));}

    private void 求截面(java.util.List<微元> 点) {
        邻域.clear();
        if(尺度.length<点.size()) 尺度=new float[点.size()];
        for(var v:点) if(v.所属()==魔力分布.参照.空间)
            邻域.computeIfAbsent(采样格(v.点()),k->new 点群尺度());
        // 每格共用一次统计，重合的点再多也不用两两比较。
        for(var v:点) {
            if(v.所属()!=魔力分布.参照.空间) continue;
            var p=v.点();
            int x=采样格(p.x),y=采样格(p.y),z=采样格(p.z);
            for(int i=x-2;i<=x+2;i++) for(int j=y-2;j<=y+2;j++) for(int k=z-2;k<=z+2;k++) {
                var 区=邻域.get(BlockPos.asLong(i,j,k));
                if(区==null) continue;
                区.纳入(p,v.份额()*v.覆盖(p.distanceToSqr(i*间距,j*间距,k*间距)/2));
            }
        }
        for(int i=0;i<点.size();i++) {
            var v=点.get(i);
            var 区=邻域.get(采样格(v.点()));
            double 径=魔力分布.扩散半径;
            if(v.所属()==魔力分布.参照.空间 && 区!=null && 区.数量()>1) {
                double 点距=区.轴长()/(区.数量()-1);
                径=clamp(max(点距,区.截面半径()),间距/2,径);
            }
            尺度[i]=(float)(径/魔力分布.扩散半径);
        }
    }

    void 采样(魔力分布 图) {
        if(图==上次) return;
        密度.clear();
        var 点=图.各份();
        if(局部.length<点.size()) 局部=new float[点.size()];
        求截面(点);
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
