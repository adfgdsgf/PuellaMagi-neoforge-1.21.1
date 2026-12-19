package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.core.registry.模组附件;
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

    public static void 清空() {过渡.clear();笔.清空();}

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
            double 深=差.dot(new Vec3(相机.getLookVector()));
            if(深<.12 || 差.lengthSqr()>远距*远距) continue;
            if(视==null) {
                视=new 空间取景(相机.getPosition(),new Vec3(相机.getLeftVector()).reverse(),
                        new Vec3(相机.getUpVector()).reverse(),new Vec3(相机.getLookVector()));
                笔.清空();
                云=new 工坊光绘.云(事件,视,时/20);
            }
            double 进度=clamp((时-动.出现)/4,0,1);
            double 亮=进度*clamp((深-.12)/团.半径(),0,1);
            if(人==mc.player && !相机.isDetached()) 亮*=.48+.52*min(1,深/(团.半径()*7));
            double 径=团.半径()*sqrt(进度);
            // 流纹与光幕共用。中心留出透过魔力观察目标的余地。
            云.落点(中,径*.53,径*1.5,0,亮*.38,雾光浓度.基准*6);
            for(int i=0;i<12;i++) {
                double 角=i*2.399963+时*.019;
                double 长=径*(.43+.095*sin(时*.11+i));
                var 点=中.add(视.右().scale(长*cos(角))).add(视.下().scale(长*sin(角)));
                云.落点(点,径*.35,径*.95,0,亮*.16,雾光浓度.基准*4);
            }
            if(团.模式()==操纵意图.方式.停驻) 驻留(视,中,径,亮,时);
            if(团.模式()==操纵意图.方式.引导)
                for(int i=0;i<3;i++) {
                    double a=时*.09+TAU*i/3;
                    笔.星(视.投影(中.add(视.右().scale(径*cos(a))).add(视.下().scale(径*sin(a)))),3.2,0x9ffaff,亮);
                }
        }
        if(云!=null) {云.显示();笔.绘制(事件,视);}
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
