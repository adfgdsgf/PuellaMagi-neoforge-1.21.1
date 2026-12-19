package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.光幕组.落点;
import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.foundation.client.surface.编辑空间;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import com.v2t.puellamagi.system.heartseed.workspace.雾团铺展;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布.微元;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.UnaryOperator;
import static java.lang.Math.*;

/** 统一到相同操作尺度再加工。每次只替换选中的微元，失去落点时不改变未命中区域。 */
final class 雾团操作 {
    private final Map<工坊幕,编辑空间> 操作=new EnumMap<>(工坊幕.class);
    private final 雾团画笔 笔;
    雾团操作(Map<工坊幕,操作表面> 表面,雾团画笔 笔) {
        表面.forEach((幕,面)->操作.put(幕,面.操作()));
        this.笔=笔;
    }
    Vec3 幕点(工坊幕 幕,Vec3 点) { return 方式(幕).表面().投影(点); }
    boolean 可落笔(落点<工坊幕> 处) {return 内容(处) && 方式(处.名()).表面().可落笔(处.点());}
    static boolean 内容(落点<工坊幕> 处) {
        return 处!=null && 处.命中().位于(0,0,处.名().半宽-6,79);
    }

    // 只有转印到表面或计算屏幕距离时才去掉观察深度。
    private static Vec3 平投(Vec3 点) {return new Vec3(点.x,点.y,0);}
    private Vec3 展开(工坊幕 幕,Vec3 局部) {return 平投(幕点(幕,局部));}
    private Vec3 映回(工坊幕 幕,Vec3 点,Vec3 原位) {
        var 新=方式(幕).表面().落点(点,2);
        return 新==null?原位:新;
    }

    编辑空间 方式(工坊幕 幕) {return 操作.get(幕);}

    int 选取(魔力分布 雾,落点<工坊幕> 处,int 排除) {
        if(!内容(处)) return -1;
        var 幕=处.名();
        var 面=方式(幕).表面();
        var 局部=面.落点(处.点(),0);
        if(局部==null) return -1;
        return 雾.主体(幕.区域,局部,排除);
    }

    /** 圈心落在缝隙里时，允许从圈内最靠近笔心的可见雾团起笔。 */
    int 圈内(魔力分布 图,落点<工坊幕> 处) {
        if(!内容(处)) return -1;
        var 面=方式(处.名()).表面();
        if(面.落点(处.点(),0)==null) return -1;
        double 最强=0;
        int 组=-1;
        for(var v:图.各份()) {
            if(v.所属()!=处.名().区域) continue;
            var 投=面.投影(v.点());
            double 力度=笔.带动(平投(投).distanceToSqr(平投(处.点())));
            if(力度>最强 && 面.可见(投)) {
                最强=力度;
                组=v.组();
            }
        }
        return 组;
    }

    /** 仅在松手处实际存在两团魔力时合流，经过或在附近聚散不改变归属。 */
    魔力分布 放下(魔力分布 图,int 组,落点<工坊幕> 处) {
        if(!内容(处) || 图.各份().get(组).所属()!=处.名().区域) return 图;
        var 点=方式(处.名()).表面().落点(处.点(),0);
        if(点==null) return 图;
        int 目标=图.主体(处.名().区域,点,组);
        if(目标<0 || 图.各份().stream().noneMatch(v->v.组()==组 && v.覆盖(点)>0)) return 图;
        return 图.合流(组,目标);
    }

    魔力分布 搬动(魔力分布 雾,int 组,落点<工坊幕> 从,落点<工坊幕> 至) {
        if(!内容(至)) return null;
        var 映射=方式(至.名()).搬运(方式(从.名()),从.点(),至.点(),雾.形心(组));
        return 映射==null?null:雾.重排(组,至.名().区域,映射);
    }

    private 魔力分布 变形(魔力分布 雾,int 组,工坊幕 幕,UnaryOperator<Vec3> 变换) {
        var 空间=方式(幕);
        return 雾.重排(组,幕.区域,p->{
            if(!空间.表面().可见(空间.表面().投影(p))) return p;
            var 原=空间.工作点(p);
            var 新=变换.apply(原);
            if(原.distanceToSqr(新)<1e-6) return p;
            var 落=空间.放置(新);
            return 落==null?p:落;
        });
    }

    魔力分布 揉捏(魔力分布 雾,int 组,工坊幕 幕,Vec3 起,Vec3 止) {
        var 空间=方式(幕);
        var 从=空间.笔尖(起);
        var 差=空间.笔尖(止).subtract(从);
        return 变形(雾,组,幕,p->p.add(差.scale(笔.带动(p.distanceToSqr(从)))));
    }

    魔力分布 调整(魔力分布 雾,int 组,工坊幕 幕,double 倍) {
        var 心=方式(幕).工作点(雾.形心(组));
        return 变形(雾,组,幕,p->心.lerp(p,倍));
    }

    一笔 起笔(魔力分布 图,int 组,工坊幕 幕) {return new 一笔(图,组,幕);}

    /** 同一笔始终从起手时的表层取量。用固定的原稿重新结算，不随预览帧数反复稀释。 */
    final class 一笔 {
        private final 编辑空间 空间;
        private final com.v2t.puellamagi.foundation.client.surface.可见表层 表层;
        private final 雾团铺展 铺展;
        private final int 起始数,组;

        一笔(魔力分布 图,int 组,工坊幕 幕) {
            this.组=组;
            起始数=图.各份().size();
            空间=方式(幕);
            表层=局部笔触.表层(图,组,空间);
            铺展=new 雾团铺展(图,组,false);
        }

        Vec3 起点(Vec3 p) {return 表层.起笔(p);}
        魔力分布 延伸(Vec3 从,Vec3 到,boolean 定形) {
            空间.扫过(从,到,笔.半径(),雾团铺展.间距,铺展::纳入);
            var 图=铺展.结果(表层::前侧);
            return 定形?图.定形(组,i->i>=起始数,true):图;
        }
    }

    /** 沿整条线段扫过固定格点。停留、快速划过和跨过表面空洞都不会凭空多出一份魔力。 */
    魔力分布 续绘(魔力分布 雾,int 组,工坊幕 幕,Vec3 起,Vec3 止) {
        return 续绘(雾,组,幕,起,止,true);
    }

    魔力分布 续绘(魔力分布 雾,int 组,工坊幕 幕,Vec3 起,Vec3 止,boolean 保持) {
        return 起笔(雾,组,幕).延伸(起,止,保持);
    }

    魔力分布 定形(魔力分布 雾,int 组,工坊幕 幕,Vec3 从,Vec3 到,boolean 保持) {
        var 触=new 局部笔触(雾,组,方式(幕).表面(),笔);
        return 触.轻扫(从,到)?雾.定形(组,触::选中,保持):雾;
    }

    聚散笔触 锁定(魔力分布 原,int 组,工坊幕 幕,Vec3 锚) {
        return new 聚散笔触(原,组,方式(幕).表面(),笔,锚);
    }

    魔力分布 描绘(魔力分布 雾,int 组,工坊幕 幕,List<魔力分布.笔点> 轨迹) {
        return 描绘(雾,组,幕,轨迹,true);
    }

    魔力分布 描绘(魔力分布 雾,int 组,工坊幕 幕,List<魔力分布.笔点> 轨迹,boolean 保持) {
        var 空间=方式(幕);
        var 路=轨迹.stream().map(v->new 魔力分布.笔点(空间.笔尖(v.点()),v.半径())).toList();
        var 画=雾.描绘(组,路,保持,空间.笔形状());
        if(画==雾) return 雾;
        var 新=new ArrayList<>(画.各份());
        for(int i=组;i<新.size();i++) {
            var v=新.get(i);
            if(v.组()!=组) continue;
            var 落=空间.放置(v.点());
            新.set(i,v.移至(落==null?雾.各份().get(i).点():落));
        }
        return new 魔力分布(新);
    }

    private 魔力分布 贴合(魔力分布 原,魔力分布 结果,int 组,工坊幕 幕) {
        if(原==结果) return 原;
        var 新=new ArrayList<>(原.各份());
        for (int i=0;i<新.size();i++) {
            var v=新.get(i);
            if(v.组()!=组) continue;
            var 值=结果.各份().get(i);
            新.set(i,值.移至(方式(幕).表面().可见(幕点(幕,v.点()))?映回(幕,值.点(),v.点()):v.点()));
        }
        return new 魔力分布(新);
    }

    魔力分布 切开(魔力分布 雾,工坊幕 幕,Vec3 刀起,Vec3 刀止) {
        Vec3 起=平投(刀起),止=平投(刀止),中=起.lerp(止,.5);
        double 最近=Double.POSITIVE_INFINITY;
        int 选中=-1;
        var d=止.subtract(起);
        for (微元 v:雾.各份()) {
            if(v.所属()!=幕.区域 || !方式(幕).表面().可见(幕点(幕,v.点()))) continue;
            var 点=展开(幕,v.点());
            double u=clamp(点.subtract(起).dot(d)/max(1e-6,d.lengthSqr()),0,1);
            if(点.distanceToSqr(起.lerp(止,u))>=魔力分布.扩散半径*魔力分布.扩散半径) continue;
            double 距=点.distanceToSqr(中);
            if(距<最近) {最近=距;选中=v.组();}
        }
        if(选中<0) return 雾;
        var 空间=方式(幕);
        var 局部=雾.重排(选中,幕.区域,空间::刀面);
        var 新=局部.切分(选中,起,止);
        return 新==局部?雾:贴合(雾,新,选中,幕);
    }
}
