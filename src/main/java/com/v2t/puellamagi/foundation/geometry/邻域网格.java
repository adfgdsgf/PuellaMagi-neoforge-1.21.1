package com.v2t.puellamagi.foundation.geometry;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/** 将一组局部坐标按查询半径分格。只排除必定在半径外的格，实际距离仍由调用方判定。 */
public final class 邻域网格 {
    private final double 边长;
    private final Long2ObjectOpenHashMap<格内点> 分格=new Long2ObjectOpenHashMap<>();

    /** 用格内实际点的包围盒过滤窄曲面和稀疏格。保留球面边界，精判仍由调用方负责。 */
    private static final class 格内点 {
        final IntArrayList 索引=new IntArrayList();
        double x0=Double.POSITIVE_INFINITY,y0=x0,z0=x0;
        double x1=Double.NEGATIVE_INFINITY,y1=x1,z1=x1;

        void 加入(Vec3 p,int i) {
            索引.add(i);
            x0=Math.min(x0,p.x); y0=Math.min(y0,p.y); z0=Math.min(z0,p.z);
            x1=Math.max(x1,p.x); y1=Math.max(y1,p.y); z1=Math.max(z1,p.z);
        }

        double 距离平方(Vec3 p) {
            double x=Math.max(0,Math.max(x0-p.x,p.x-x1));
            double y=Math.max(0,Math.max(y0-p.y,p.y-y1));
            double z=Math.max(0,Math.max(z0-p.z,p.z-z1));
            return x*x+y*y+z*z;
        }
    }

    public 邻域网格(double 半径) {
        if(!(半径>0 && Double.isFinite(半径))) throw new IllegalArgumentException("查询半径无效");
        边长=半径;
    }

    private int 格(double v) {return (int)Math.floor(v/边长);}
    public void 清空() {分格.clear();}

    public void 加入(Vec3 p,int 索引) {
        long 格号=BlockPos.asLong(格(p.x),格(p.y),格(p.z));
        分格.computeIfAbsent(格号,k->new 格内点()).加入(p,索引);
    }

    public boolean 附近存在(Vec3 p,IntPredicate 命中) {
        int x=格(p.x),y=格(p.y),z=格(p.z);
        for(int i=x-1;i<=x+1;i++) for(int j=y-1;j<=y+1;j++) for(int k=z-1;k<=z+1;k++) {
            var 格内=分格.get(BlockPos.asLong(i,j,k));
            if(格内==null || 格内.距离平方(p)>边长*边长) continue;
            var 列表=格内.索引;
            for(int n=0;n<列表.size();n++) if(命中.test(列表.getInt(n))) return true;
        }
        return false;
    }

    public void 遍历附近(Vec3 p,IntConsumer 处理) {
        附近存在(p,i->{处理.accept(i);return false;});
    }
}
