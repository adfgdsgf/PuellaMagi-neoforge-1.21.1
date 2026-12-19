package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.energy.截面分布;
import java.util.List;
import java.util.WeakHashMap;
import com.v2t.puellamagi.foundation.client.surface.正交取景;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型;
import net.minecraft.client.gui.GuiGraphics;
import com.v2t.puellamagi.system.heartseed.flow.操纵意图;
import com.v2t.puellamagi.system.heartseed.flow.雾团快照;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import java.util.HashMap;
import java.util.Map;
import static java.lang.Math.*;

/** 一次提交所有在场的雾。只在相邻快照间插值，不预测命中或移动玩家视角。 */
public final class 魔力团绘制 {
    private 魔力团绘制() {}
    private static final Map<AbstractClientPlayer,显现> 过渡=new HashMap<>();
    private static final 空间画笔 笔=new 空间画笔();

    // 几何不变时转动镜头或改变 UI 比例均不重新测量。缓存值不持有键。
    private static final Map<球组,List<雾光浓度.显影>> 材质=new WeakHashMap<>();
    private static final 能量截面 基准截面=new 能量截面(1,魔力造型.初始半径);
    public static void 清空() {过渡.clear();材质.clear();笔.清空();}

    private static final class 显现 {
        private 雾团快照 上次;
        private Vec3 从;
        private double 起刻;
        private final double 出现;

        显现(雾团快照 团,double 时) {从=团.位置();上次=团;出现=起刻=时;}
        Vec3 位置(雾团快照 团,double 时) {
            var 现=从.lerp(上次.位置(),clamp(时-起刻,0,1));
            if(!上次.位置().equals(团.位置())) {
                从=现;
                起刻=时;
                上次=团;
            }
            return 现;
        }
    }

    public static void 绘制(RenderLevelStageEvent 事件) {
        var mc=Minecraft.getInstance();
        if(mc.level==null) return;
        var 相机=事件.getCamera();
        double 时=mc.level.getGameTime()+ (double)相机.getPartialTickTime();
        double 远距=mc.options.getEffectiveRenderDistance()*16.;
        空间取景 视=null;
        工坊光绘.云 云=null;
        过渡.keySet().removeIf(p->p.isRemoved() || !p.hasData(模组附件.魔力显现));
        for(var 人:mc.level.players()) {
            if(!人.hasData(模组附件.魔力显现) || 人.isSpectator() || 人.isInvisibleTo(mc.player)) continue;
            var 团=人.getData(模组附件.魔力显现);
            if(团.半径()<=0) continue;
            var 动=过渡.computeIfAbsent(人,k->new 显现(团,时));
            var 中=动.位置(团,时);
            var 差=中.subtract(相机.getPosition());
            if(差.lengthSqr()>远距*远距) continue;
            if(视==null) {
                视=new 空间取景(相机.getPosition(),new Vec3(相机.getLeftVector()).reverse(),
                        new Vec3(相机.getUpVector()).reverse(),new Vec3(相机.getLookVector()));
                笔.清空();
                云=new 工坊光绘.云(事件,视,时/20);
            }
            double 进度=clamp((时-动.出现)/4,0,1);
            double 深=差.dot(视.前());
            boolean 第一人称=人==mc.player && !相机.isDetached();
            double 亮=进度*clamp((深-.12)/团.半径(),0,1);
            double 径=团.半径()*sqrt(进度);
            var 形=团.轮廓();
            var 影=显影(形);
            int 序=0;
            for(var 球:形.各球()) {
                var 点=中.add(球.偏移());
                double 距=点.subtract(视.眼()).dot(视.前());
                double 光=进度*clamp((距-.12)/球.半径(),0,1);
                if(第一人称) 光*=.48+.52*min(1,距/(球.半径()*7));
                雾片(云,视,点,球.半径()*sqrt(进度),光,影.get(序++),时,形.各球().size()==1);
            }
            if(深<.12) continue;
            if(团.模式()==操纵意图.方式.停驻) 驻留(视,中,径,亮,时);
            if(团.模式()==操纵意图.方式.引导)
                for(int i=0;i<3;i++) {
                    double a=时*.09+TAU*i/3;
                    笔.星(视.投影(中.add(视.右().scale(径*cos(a))).add(视.下().scale(径*sin(a)))),3.2,0x9ffaff,亮);
                }
        }
        if(云!=null) {云.显示();笔.绘制(事件,视);}
    }

    private static final 空间取景 画面=new 空间取景(Vec3.ZERO,new Vec3(1,0,0),new Vec3(0,1,0),new Vec3(0,0,1));

    /** 编辑器的轮廓、流纹和世界物体共用同一雾场。 */
    public static void 预览(GuiGraphics g,正交取景 镜头,球组 形,Vec3 支点,int x,int y,double 秒) {
        g.flush();
        var 云=new 工坊光绘.云(g.pose().last().pose(),画面,秒);
        var 影=显影(形);
        int i=0;
        for(var 球:形.各球()) {
            var 点=镜头.投影(支点.add(球.偏移()));
            雾片(云,画面,点.add(x,y,140),球.半径()*镜头.单位(),1,影.get(i++),秒*20,形.各球().size()==1);
        }
        云.显示();
    }

    private static List<雾光浓度.显影> 显影(球组 形) {
        return 材质.computeIfAbsent(形,轮廓->{
            double 单位=雾光浓度.基准/基准截面.面密度();
            return 截面分布.测量(轮廓,基准截面).stream()
                    .map(v->雾光浓度.显影(v.自身密度()*单位,v.局部密度()*单位,0,1)).toList();
        });
    }

    private static void 雾片(工坊光绘.云 云,空间取景 视,Vec3 中,double 径,double 亮,雾光浓度.显影 影,double 时,boolean 独立) {
        if (亮<=0 || 径<=0 || 影.贡献()<=0) return;
        float 色=影.面密度();
        亮*=影.贡献();
        if(!独立) {
            云.落点(中,径*.78,径*1.65,0,亮*3.8,色);
            return;
        }
        云.落点(中,径*.56,径*1.55,0,亮*1.65,色);
        for(int i=0;i<12;i++) {
            double 角=i*2.399963+时*.019;
            double 长=径*(.43+.095*sin(时*.11+i));
            var 点=中.add(视.右().scale(长*cos(角))).add(视.下().scale(长*sin(角)));
            云.落点(点,径*.37,径*.98,0,亮*.43,色);
        }
    }

    private static void 驻留(空间取景 视,Vec3 中,double 径,double 亮,double 时) {
        for(int i=0;i<3;i++) {
            double 始=TAU*i/3+时*.012;
            var 前=视.投影(中.add(cos(始)*径,sin(始)*径*.28,sin(始)*径));
            for(int j=1;j<=16;j++) {
                double a=始+j*TAU/60;
                var 后=视.投影(中.add(cos(a)*径,sin(a)*径*.28,sin(a)*径));
                笔.线(前,后,.85,0xffdf99,亮*sin(PI*j/16));
                if(j==8) 笔.星(后,3,0xffefbc,亮);
                前=后;
            }
        }
    }
}
