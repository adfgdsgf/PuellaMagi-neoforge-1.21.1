package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.光幕组.落点;
import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import com.v2t.puellamagi.system.heartseed.workspace.雾团铺展;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布.微元;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.UnaryOperator;
import static java.lang.Math.*;

/** 统一到相同操作尺度再加工。每次只替换选中的微元，失去落点时不改变未命中区域。 */
final class 雾团操作 {
    private final Map<工坊幕,操作表面> 表面;
    private final 雾团画笔 笔;
    雾团操作(Map<工坊幕,操作表面> 表面,雾团画笔 笔) {
        this.表面=Map.copyOf(表面);
        this.笔=笔;
    }
    Vec3 幕点(工坊幕 幕,Vec3 点) { return 表面.get(幕).投影(点); }
    boolean 可落笔(落点<工坊幕> 处) {return 内容(处) && 表面.get(处.名()).可落笔(处.点());}
    static boolean 内容(落点<工坊幕> 处) {
        return 处!=null && 处.命中().位于(0,0,处.名().半宽-6,79);
    }

    // 光幕共用同一把尺，换面只改变坐标系。Z 是表面深度，不参与平面手势。
    private static Vec3 平投(Vec3 点) {return new Vec3(点.x,点.y,0);}
    private Vec3 展开(工坊幕 幕,Vec3 局部) {return 平投(幕点(幕,局部));}
    private Vec3 映回(工坊幕 幕,Vec3 点,Vec3 原位) {
        var 新=表面.get(幕).落点(点,2);
        return 新==null?原位:新;
    }

    /** 转移时落在轮廓外的部分沿原方向向内收束，避免全挤在抓取点。 */
    private Vec3 贴入(操作表面 面,Vec3 目标,Vec3 指针,Vec3 锚) {
        var 点=面.落点(目标,0);
        if(点!=null) return 点;
        int n=(int)ceil(目标.distanceTo(指针)/2);
        for(int i=1;i<n;i++) {
            点=面.落点(目标.lerp(指针,i/(double)n),0);
            if(点!=null) return 点;
        }
        return 锚;
    }

    int 选取(魔力分布 雾,落点<工坊幕> 处,int 排除) {
        if(!内容(处)) return -1;
        var 幕=处.名();
        var 面=表面.get(幕);
        var 局部=面.落点(处.点(),0);
        if(局部==null) return -1;
        int 编号=-1;
        double 限=魔力分布.扩散半径*魔力分布.扩散半径;
        for(var v:雾.各份()) {
            if(v.所属()!=幕.区域 || v.组()==排除) continue;
            // 与显影一致，检查指针所指表面收到的贡献，不以雾心是否可见判断。
            double 距=面.附着()?局部.distanceToSqr(v.点()):展开(幕,v.点()).distanceToSqr(处.点());
            if(距<限) {限=距;编号=v.组();}
        }
        return 编号;
    }

    魔力分布 搬动(魔力分布 雾,int 组,落点<工坊幕> 从,落点<工坊幕> 至) {
        if(!内容(至)) return null;
        var 面=表面.get(至.名());
        var 锚=面.落点(至.点(),2);
        if(锚==null) return null;
        Vec3 偏移=平投(至.点().subtract(从.点()));
        var 新=雾.重排(组,至.名().区域,p->贴入(面,展开(从.名(),p).add(偏移),至.点(),锚));
        return 面.附着()?新.定形(组):新;
    }

    private 魔力分布 变形(魔力分布 雾,int 组,工坊幕 幕,UnaryOperator<Vec3> 操作) {
        return 雾.重排(组,幕.区域,p->{
            var 投=幕点(幕,p);
            if(!表面.get(幕).可见(投)) return p;
            var 原=平投(投);
            var 新=操作.apply(原);
            return 原.distanceToSqr(新)<1e-6?p:映回(幕,新,p);
        });
    }

    魔力分布 揉捏(魔力分布 雾,int 组,工坊幕 幕,Vec3 起,Vec3 止) {
        var 从=平投(起);
        var 差=平投(止).subtract(从);
        return 变形(雾,组,幕,p->p.add(差.scale(笔.带动(p.distanceToSqr(从))))).定形(组);
    }

    魔力分布 调整(魔力分布 雾,int 组,工坊幕 幕,double 倍) {
        var 中=展开(幕,雾.中心(组));
        return 变形(雾,组,幕,p->中.lerp(p,倍));
    }

    boolean 可续绘(魔力分布 雾,int 组,工坊幕 幕) {
        return 表面.get(幕).附着() || 雾.各份().get(组).定形();
    }

    /** 沿整条线段扫过固定格点。停留、快速划过和跨过表面空洞都不会凭空多出一份魔力。 */
    魔力分布 续绘(魔力分布 雾,int 组,工坊幕 幕,Vec3 起,Vec3 止) {
        var 面=表面.get(幕);
        var 铺展=new 雾团铺展(雾,组);
        double 笔径=笔.半径(),步=笔.步长();
        double dx=止.x-起.x,dy=止.y-起.y;
        double 长方=max(1e-9,dx*dx+dy*dy);
        for(double y=ceil((min(起.y,止.y)-笔径)/步)*步;y<=max(起.y,止.y)+笔径;y+=步)
            for(double x=ceil((min(起.x,止.x)-笔径)/步)*步;x<=max(起.x,止.x)+笔径;x+=步) {
                double t=clamp(((x-起.x)*dx+(y-起.y)*dy)/长方,0,1);
                if(pow(x-起.x-t*dx,2)+pow(y-起.y-t*dy,2)>笔径*笔径) continue;
                var 落=面.落点(new Vec3(x,y,0),0);
                if(落!=null) 铺展.铺向(落,步*.8);
            }
        return 铺展.结果();
    }

    魔力分布 描绘(魔力分布 雾,int 组,工坊幕 幕,List<魔力分布.笔点> 轨迹) {
        var 画=雾.描绘(组,轨迹);
        return 贴合(雾,画,组,幕);
    }

    private 魔力分布 贴合(魔力分布 原,魔力分布 结果,int 组,工坊幕 幕) {
        if(原==结果) return 原;
        var 新=new ArrayList<>(原.各份());
        for (int i=0;i<新.size();i++) {
            var v=新.get(i);
            if(v.组()!=组) continue;
            var 值=结果.各份().get(i);
            新.set(i,值.移至(表面.get(幕).可见(幕点(幕,v.点()))?映回(幕,值.点(),v.点()):v.点()));
        }
        return new 魔力分布(新);
    }

    魔力分布 切开(魔力分布 雾,工坊幕 幕,Vec3 刀起,Vec3 刀止) {
        Vec3 起=平投(刀起),止=平投(刀止),中=起.lerp(止,.5);
        double 最近=Double.POSITIVE_INFINITY;
        int 选中=-1;
        var d=止.subtract(起);
        for (微元 v:雾.各份()) {
            if(v.所属()!=幕.区域 || !表面.get(幕).可见(幕点(幕,v.点()))) continue;
            var 点=展开(幕,v.点());
            double u=clamp(点.subtract(起).dot(d)/max(1e-6,d.lengthSqr()),0,1);
            if(点.distanceToSqr(起.lerp(止,u))>=49) continue;
            double 距=点.distanceToSqr(中);
            if(距<最近) {最近=距;选中=v.组();}
        }
        if(选中<0) return 雾;
        var 局部=雾.重排(选中,幕.区域,p->展开(幕,p));
        var 新=局部.切分(选中,起,止);
        return 新==局部?雾:贴合(雾,新,选中,幕);
    }
}
