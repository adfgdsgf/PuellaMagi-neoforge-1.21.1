package com.v2t.puellamagi.foundation.client.surface;

import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.geometry.笔形;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import static java.lang.Math.*;

/** 笔尖、物体、笔径均在同一局部空间内。旋转观察方向只影响射线。 */
public record 立体操作(立体投影 表面) implements 编辑空间 {
    @Override public 笔形 笔形状() {return 笔形.随行截面;}
    @Override public Vec3 笔尖(Vec3 p) {return 表面.落点(p,0);}
    @Override public Vec3 聚散中心(Vec3 指针,Vec3 重心) {
        return 笔尖(表面.经过(指针,表面.投影(重心).z));
    }
    @Override public Vec3 工作点(Vec3 p) {return p;}
    @Override public Vec3 刀面(Vec3 p) {return 表面.投影(p);}
    @Override public Vec3 放置(Vec3 p) {return 表面.限位(p);}

    @Override public 可见表层 表层(int 总数,java.util.function.IntFunction<Vec3> 取点,double 半径) {
        return 可见表层.投影(表面,总数,取点,半径);
    }
    @Override public 握持 抓取(Vec3 指针) {
        var 抓点=表面.反投影(指针);
        return new 握持() {
            public Vec3 平移(Vec3 当前) {return 表面.反投影(当前).subtract(抓点);}
            public boolean 锁定选区() {return true;}
            private double 深=指针.z;
            public Double 深度() {return 深;}
            public boolean 推拉(double 刻度) {
                // 等比调整眼距，远处大步、近处微调。向前滚送远，向后滚拉近。
                double 距=表面.眼距();
                深=clamp(距-(距-深)*pow(2,刻度/20),-表面.半径(),min(表面.半径(),距*.88));
                return true;
            }
        };
    }

    @Override public UnaryOperator<Vec3> 搬运(编辑空间 来源,Vec3 从,Vec3 至,Vec3 形心) {
        if(来源==this) {
            var 位移=抓取(从).平移(至);
            return p->p.add(位移);
        }
        var 锚=来源.表面().落点(从,2);
        var 抓=来源.表面().投影(锚==null?形心:锚);
        return p->笔尖(来源.表面().投影(p).subtract(抓).add(至));
    }

    /** 笔宽只控制视平面内的圆面。厚度来自材料自身，沿视线走多远只由起止笔深决定。 */
    @Override public void 扫过(Vec3 从,Vec3 到,double 半径,double 间距,Consumer<Vec3> 接收) {
        if(!(间距>0) || !Double.isFinite(间距) || !(半径>=0) || !Double.isFinite(半径))
            throw new IllegalArgumentException("无效的取样间距或笔径");
        var 面=表面.取景();
        var a=面.局部(表面.世界(笔尖(从)));
        var b=面.局部(表面.世界(笔尖(到)));
        int 段数=max(1,(int)ceil(a.distanceTo(b)/间距));
        double 限=表面.半径()*表面.半径();
        for(int i=0;i<=段数;i++) {
            var 轴=a.lerp(b,(double)i/段数);
            接收.accept(表面.限位(表面.局部(面.世界(轴))));
            for(double y=ceil((轴.y-半径)/间距)*间距;y<=轴.y+半径;y+=间距)
                for(double x=ceil((轴.x-半径)/间距)*间距;x<=轴.x+半径;x+=间距) {
                    var p=new Vec3(x,y,轴.z);
                    if(p.lengthSqr()>限 || p.distanceToSqr(轴)>半径*半径) continue;
                    接收.accept(表面.局部(面.世界(p)));
                }
        }
    }
}
