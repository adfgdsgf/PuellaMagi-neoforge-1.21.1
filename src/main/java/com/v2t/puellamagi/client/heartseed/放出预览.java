package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.放出阵列;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.system.heartseed.魔力弹道;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.ArrayList;
import com.v2t.puellamagi.system.heartseed.放出进程;
import com.v2t.puellamagi.system.heartseed.放出节奏;
import static java.lang.Math.*;

/** 正面显示准星相对位置。右侧将同一组弹道斜投影，循环只用于观察一轮放出。 */
final class 放出预览 {
    private 放出阵列 上次;
    private final 试放 播放=new 试放();

    /** 用和服务端相同的进程模拟一次按住、松手，预览不访问玩家账本。 */
    private static final class 试放 implements 放出进程.输出 {
        private record 出发(int 时刻,double 量) {}
        private final ArrayList<出发> 发射=new ArrayList<>();
        private 放出节奏 节奏;
        private int 刻,松手;
        private double 开始,周期,飞行;
        public double 供能(int 刻数) {return (double)刻数/放出节奏.单位;}
        public void 放出(double 量) {
            if(!节奏.持续() || 发射.isEmpty()) 发射.add(new 出发(刻,量));
        }
        public void 蓄力(double 进度) {}

        void 更新(放出节奏 新,double 时) {
            if(新.equals(节奏)) return;
            节奏=新;
            开始=时;
            发射.clear();
            飞行=18.*新.射程()/新.速度();
            var 过程=new 放出进程(新,this,0);
            松手=新.触发()==放出节奏.起手.松开?新.蓄力刻数():新.首发刻数()+(新.持续()?36:新.循环()?max(30,新.间隔()*新.次数()):1);
            for(刻=0;过程.推进(刻,刻==松手);刻++) {}
            周期=刻+(新.持续()?10:飞行+7);
        }
    }
    private List<魔力弹道> 弹道=List.of();
    private static final Vec3 起点=new Vec3(1.62,-.60,0);
    private static final Vec3 前=new Vec3(0,0,1);

    void 绘制(GuiGraphics g,放出阵列 稿,int x,int y,int 选,魔力底色 色) {
        if(稿!=上次) {
            上次=稿;
            弹道=稿.各点().isEmpty()?List.of():魔力弹道.布置(Vec3.ZERO,1,1,1,false,稿.分支(前,0));
        }
        double 时=Util.getMillis()*.001;
        var 规则=稿.节奏();
        播放.更新(规则,时);
        double 进度=(时-播放.开始)*20%播放.周期;
        魔力光绘.平面(g,x,y,100,画->{
            画.调色(色);
            画.晕(Vec3.ZERO,.76,.25,魔力光绘.湛蓝,.33,64);
            画.闪光(Vec3.ZERO,.11,.7);
            double 蓄=进度>=规则.首发刻数()?0:规则.要蓄力()?min(1,进度/规则.蓄力刻数()):.2;
            画.星芒(起点,.034+.065*蓄,.85);
            if(蓄>0) 画.晕(起点,.19*蓄,.58,魔力光绘.冰蓝,.52,24);
            double t=时*.69%1;
            for(int i=0;i<弹道.size();i++) {
                var 路=弹道.get(i);
                var 星=稿.各点().get(i);
                double r=路.初始().尺度();
                var p=new Vec3(星.右()*.01,星.上()*.01,0);
                if(p.lengthSqr()>0) {
                    var 法=p.cross(前).normalize();
                    画.带(Vec3.ZERO,p,法,法,.008,.28,魔力光绘.冰蓝);
                    画.晕(p.scale(t),.024,.72*sin(PI*t),魔力光绘.银白,.6,9);
                }
                画.星芒(p,(.013+.056*r)*(1+.06*sin(时*4)),选==i?1:.47+.53*r);
                var 方向=路.位置(1);
                var 射向=new Vec3(-方向.x*.96,方向.y*.38+方向.z*.60,0);
                var 法=射向.cross(前).normalize();
                var 终=起点.add(射向.scale(规则.射程()*.01));
                画.带(起点,终,法,法,.005,.24,魔力光绘.冰蓝);
                画.晕(终,.023,.72,魔力光绘.冰蓝,.5,9);
                for(var 发:播放.发射) {
                    double u=(进度-发.时刻())/播放.飞行;
                    if(u<0) break;
                    if(规则.持续()) {
                        if(进度<播放.松手) {
                            画.带(起点,终,法,法,.06*r,.6,魔力光绘.湛蓝);
                            画.带(起点,终,法,法,.018*r,.96,魔力光绘.银白);
                            画.星芒(起点.lerp(终,u%1),.04*r,.86);
                        }
                    } else if(u<1) {
                        var 弹=起点.lerp(终,u);
                        var 尾=起点.lerp(终,max(0,u-.26));
                        double 亮=min(1,sin(PI*u)*4),粗=r*sqrt(发.量());
                        画.带(尾,弹,Vec3.ZERO,法,.035*粗,亮*.66,魔力光绘.湛蓝);
                        画.带(尾,弹,Vec3.ZERO,法,.012*粗,亮,魔力光绘.银白);
                        画.星芒(弹,.034*粗,亮);
                    }
                }
            }
        });
        g.pose().pushPose();
        g.pose().translate(0,0,220);
        for(int i=0;i<稿.各点().size();i++) {
            var 星=稿.各点().get(i);
            int u=x+星.右(),v=y-星.上();
            if(i==选) {
                double 份额=弹道.get(i).初始().份量();
                画板图元.弧(g,u,v,10,10,0,2*PI,0x8872cbea);
                画板图元.弧(g,u,v,10,10,-PI/2,2*PI*份额-PI/2,0xffffdf91);
            }
            画板图元.菱形(g,u,v,2,选==i?0xffffd884:0xfff6ffff);
        }
        g.pose().popPose();
    }
}
