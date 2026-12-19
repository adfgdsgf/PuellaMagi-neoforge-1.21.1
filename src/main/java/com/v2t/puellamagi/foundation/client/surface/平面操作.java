package com.v2t.puellamagi.foundation.client.surface;

import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.geometry.笔形;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import static java.lang.Math.*;

/** 屏幕上的圆头笔。平面和有遮挡的模型表面共用，落点交给可见面决定。 */
public record 平面操作(操作表面 表面) implements 编辑空间 {
    @Override public 笔形 笔形状() {return 笔形.圆面;}
    @Override public Vec3 笔尖(Vec3 p) {return new Vec3(p.x,p.y,0);}
    @Override public Vec3 工作点(Vec3 p) {return 笔尖(表面.投影(p));}
    @Override public Vec3 刀面(Vec3 p) {return 工作点(p);}
    @Override public Vec3 放置(Vec3 p) {return 表面.落点(p,0);}

    @Override public Vec3 可触投影(Vec3 局部,double 范围) {
        var 投=表面.投影(局部);
        if(!表面.可见(投)) return null;
        var p=放置(投);
        return p!=null && p.distanceToSqr(局部)<范围*范围?投:null;
    }

    @Override public Vec3 移动(Vec3 原,Vec3 目标,double 跨距) {
        if(!表面.附着()) return 放置(目标);
        var 从=工作点(原);
        int 步=max(1,(int)ceil(从.distanceTo(目标)));
        var 前=原;
        for(int i=1;i<=步;i++) {
            var 下=放置(从.lerp(目标,i/(double)步));
            if(下==null || 下.distanceToSqr(前)>跨距*跨距) break;
            前=下;
        }
        return 前;
    }

    @Override public UnaryOperator<Vec3> 搬运(编辑空间 来源,Vec3 从,Vec3 至,Vec3 形心) {
        var 锚=表面.落点(至,2);
        if(锚==null) return null;
        var 偏移=笔尖(至.subtract(从));
        return p->{
            var 目标=笔尖(来源.表面().投影(p)).add(偏移);
            int n=max(1,(int)ceil(目标.distanceTo(至)/2));
            for(int i=0;i<n;i++) {
                var 点=放置(目标.lerp(至,i/(double)n));
                if(点!=null) return 点;
            }
            return 锚;
        };
    }

    @Override public void 扫过(Vec3 从,Vec3 到,double 半径,double 间距,Consumer<Vec3> 接收) {
        var a=笔尖(从);var b=笔尖(到);
        var 终=放置(b);
        if(终!=null) 接收.accept(终);
        for(int y=(int)ceil(min(a.y,b.y)-半径);y<=max(a.y,b.y)+半径;y++)
            for(int x=(int)ceil(min(a.x,b.x)-半径);x<=max(a.x,b.x)+半径;x++) {
                var p=new Vec3(x,y,0);
                if(编辑空间.线距平方(p,a,b)>半径*半径) continue;
                var 落=放置(p);
                if(落!=null) 接收.accept(落);
            }
    }
}
