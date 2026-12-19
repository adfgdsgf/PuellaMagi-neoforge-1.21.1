package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.光幕组.落点;
import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布.微元;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.UnaryOperator;
import static java.lang.Math.*;

/** 统一到相同操作尺度再加工。每次只替换选中的微元，失去落点时不改变未命中区域。 */
final class 雾团操作 {
    private final Map<工坊幕,操作表面> 表面;
    雾团操作(Map<工坊幕,操作表面> 表面) { this.表面=Map.copyOf(表面); }
    Vec3 幕点(工坊幕 幕,Vec3 点) { return 表面.get(幕).投影(点); }
    boolean 可落笔(落点<工坊幕> 处) {return 内容(处) && 表面.get(处.名()).可落笔(处.点());}
    static boolean 内容(落点<工坊幕> 处) {
        return 处!=null && 处.命中().位于(0,0,处.名().半宽-6,79);
    }

    private static Vec3 归一(工坊幕 幕,Vec3 点) {return new Vec3(点.x/幕.比,点.y/幕.比,0);}
    private Vec3 展开(工坊幕 幕,Vec3 局部) {return 归一(幕,幕点(幕,局部));}
    private Vec3 映回(工坊幕 幕,Vec3 标准点,Vec3 原位) {
        var 新=表面.get(幕).落点(标准点.scale(幕.比),max(2,幕.比*14));
        return 新==null?原位:新;
    }

    int 选取(魔力分布 雾,落点<工坊幕> 处,int 排除) {
        if(!内容(处)) return -1;
        var 幕=处.名();
        int 编号=-1;
        double 限=pow(max(4.2,13*幕.比),2);
        for(var v:雾.各份()) {
            if(v.所属()!=幕.区域 || v.组()==排除) continue;
            var 投=幕点(幕,v.点());
            if(!表面.get(幕).可见(投)) continue;
            double 距=pow(投.x-处.点().x,2)+pow(投.y-处.点().y,2);
            if(距<限) {限=距;编号=v.组();}
        }
        return 编号;
    }

    魔力分布 搬动(魔力分布 雾,int 组,落点<工坊幕> 从,落点<工坊幕> 至) {
        if(!内容(至)) return null;
        var 锚=表面.get(至.名()).落点(至.点(),2);
        if(锚==null) return null;
        Vec3 偏移=归一(至.名(),至.点()).subtract(归一(从.名(),从.点()));
        return 雾.重排(组,至.名().区域,p->映回(至.名(),展开(从.名(),p).add(偏移),锚));
    }

    private 魔力分布 变形(魔力分布 雾,int 组,工坊幕 幕,UnaryOperator<Vec3> 操作) {
        return 雾.重排(组,幕.区域,p->{
            var 投=幕点(幕,p);
            if(!表面.get(幕).可见(投)) return p;
            var 原=归一(幕,投);
            var 新=操作.apply(原);
            return 原.distanceToSqr(新)<1e-6?p:映回(幕,新,p);
        });
    }

    魔力分布 揉捏(魔力分布 雾,int 组,工坊幕 幕,Vec3 起,Vec3 止) {
        var 从=归一(幕,起);
        var 差=归一(幕,止).subtract(从);
        return 变形(雾,组,幕,p->p.add(差.scale(exp(-p.distanceToSqr(从)/(24*24))))).定形(组);
    }

    魔力分布 调整(魔力分布 雾,int 组,工坊幕 幕,double 倍) {
        var 中=展开(幕,雾.中心(组));
        return 变形(雾,组,幕,p->中.lerp(p,倍));
    }

    魔力分布 描绘(魔力分布 雾,int 组,工坊幕 幕,List<Vec3> 轨迹) {
        var 画=雾.描绘(组,轨迹.stream().map(p->归一(幕,p)).toList());
        return 贴合(雾,画,组,幕);
    }

    private 魔力分布 贴合(魔力分布 原,魔力分布 结果,int 组,工坊幕 幕) {
        if(原==结果) return 原;
        var 新=new ArrayList<>(原.各份());
        for (int i=0;i<新.size();i++) {
            var v=新.get(i);
            if(v.组()!=组) continue;
            var 值=结果.各份().get(i);
            新.set(i,值.移至(映回(幕,值.点(),v.点())));
        }
        return new 魔力分布(新);
    }

    魔力分布 切开(魔力分布 雾,工坊幕 幕,Vec3 刀起,Vec3 刀止) {
        Vec3 起=归一(幕,刀起),止=归一(幕,刀止),中=起.lerp(止,.5);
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
