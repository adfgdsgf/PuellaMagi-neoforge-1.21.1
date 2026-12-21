package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.放出阵列;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.system.heartseed.魔力弹道;
import net.minecraft.Util;
import com.v2t.puellamagi.system.heartseed.放出供给;
import com.v2t.puellamagi.system.heartseed.放出分布;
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
    private 放出显影 光;
    private final 试放 播放=new 试放();

    /** 用和服务端相同的进程模拟一次按住、松手，预览不访问玩家账本。 */
    private static final class 试放 implements 放出进程.输出 {
        private record 出发(int 时刻,double 量) {}
        private final ArrayList<出发> 发射=new ArrayList<>();
        private 放出节奏 节奏;
        private int 刻,松手,档位;
        private double 开始,周期,飞行,缩放;
        private 放出显影 首发光;
        private 放出供给 流量;
        public 放出供给 流量() {return 流量;}
        public double 供能(放出供给 需求) {return 需求.份量()*档位;}
        public void 放出(double 量) {
            if(!节奏.持续() || 发射.isEmpty()) 发射.add(new 出发(刻,量));
        }
        public void 蓄力(double 进度) {}

        void 更新(放出节奏 新,double 时) {
            var 玩家=net.minecraft.client.Minecraft.getInstance().player;
            var 当前=放出供给.每刻(玩家);
            int 投入=基础技能.魔力放出.获取投入档位(玩家);
            if(新.equals(节奏) && 当前.equals(流量) && 投入==档位) return;
            档位=投入;
            流量=当前;
            开始=时;
            节奏=新;
            发射.clear();
            飞行=18.*新.射程比例()/新.弹速比例();
            var 过程=new 放出进程(新,this,0);
            松手=新.触发()==放出节奏.起手.松开?新.蓄力刻数():新.首发刻数()+(新.持续()?36:新.循环()?max(30,新.间隔()*新.次数()):1);
            for(刻=0;过程.推进(刻,刻==松手);刻++) {}
            周期=刻+(新.持续()?10:飞行+7);
            double 峰值=发射.stream().mapToDouble(出发::量).max().orElse(1);
            首发光=放出显影.读取(魔力弹道.截面(峰值));
            // 按单枚的量缩放预览；同时多放几枚不会让每枚的画面变小。
            缩放=min(1,1.15/sqrt(峰值/新.每道弹数()));
        }
    }
    private List<魔力弹道> 弹道=List.of(),星位=List.of();
    private long 上轮=-1;
    private static final Vec3 起点=new Vec3(1.62,-.63,0);
    private static final Vec3 前=new Vec3(0,0,1);

    void 绘制(GuiGraphics g,放出阵列 稿,int x,int y,int 选,魔力底色 色) {
        double 时=Util.getMillis()*.001;
        var 规则=稿.节奏();
        播放.更新(规则,时);
        double 已过=(时-播放.开始)*20;
        double 进度=已过%播放.周期;
        long 轮=(long)(已过/播放.周期);
        if(稿!=上次 || 轮!=上轮) {
            上次=稿;
            上轮=轮;
            var 轴=稿.分支(前,0);
            星位=轴.isEmpty()?List.of():魔力弹道.布置(Vec3.ZERO,1,1,1,false,轴);
            弹道=稿.超量() || 轴.isEmpty()?List.of():魔力弹道.布置(Vec3.ZERO,1,1,1,false,
                    放出分布.齐射(轴,规则,new java.util.Random(轮)::nextDouble));
            光=放出显影.读取(魔力弹道.截面(1));
        }
        魔力光绘.平面(g,x,y,100,画->{
            画.调色(色);
            画.晕(Vec3.ZERO,.76,.25,魔力光绘.湛蓝,.33,64);
            画.闪光(Vec3.ZERO,.11,.7);
            double 蓄=进度>=规则.首发刻数()?0:规则.要蓄力()?min(1,进度/规则.蓄力刻数()):.2;
            光.光核(画,起点,(.032+.04*蓄)*sqrt(光.径比()),.85);
            double t=时*.69%1;
            for(int i=0;i<星位.size();i++) {
                var 路=星位.get(i);
                var 星=稿.各点().get(i);
                double r=路.初始().尺度();
                double 尺寸=光.尺度(路.初始());
                var p=new Vec3(星.右()*.01,星.上()*.01,0);
                if(p.lengthSqr()>0) {
                    var 法=p.cross(前).normalize();
                    画.带(Vec3.ZERO,p,法,法,.008,.28,魔力光绘.冰蓝);
                    画.晕(p.scale(t),.024,.72*sin(PI*t),魔力光绘.银白,.6,9);
                }
                光.光核(画,p,(.008+.041*尺寸)*(1+.06*sin(时*4)),选==i?1:.47+.53*r);
            }
            for(var 路:弹道) {
                var 方向=路.位置(1);
                var 射向=new Vec3(-方向.x*.96,方向.y*.30+方向.z*.50,0);
                var 法=射向.cross(前).normalize();
                var 终=起点.add(射向.scale(规则.射程比例()));
                画.带(起点,终,法,法,.005,.24,魔力光绘.冰蓝);
                画.晕(终,.023,.72,魔力光绘.冰蓝,.5,9);
                for(var 发:播放.发射) {
                    double u=(进度-发.时刻())/播放.飞行;
                    if(u<0) break;
                    if(规则.持续()) {
                        if(进度<播放.松手) {
                            光.束(画,起点,终,法,.035*光.尺度(路.初始()),进度);
                        }
                    } else if(u>=1) {
                        double 散=(u-1)*播放.飞行/魔力弹特效.散逸时间;
                        if(散>=1) continue;
                        double 半径=放出分布.扩散半径(发.量()*路.初始().份量());
                        if(半径<=0) continue;
                        double 径=半径*.045*(1-pow(1-散,3));
                        for(int n=0;n<16;n++) {
                            double 角=n*PI/8;
                            画.晕(终.add(cos(角)*径,sin(角)*径,0),.023,1-散,魔力光绘.冰蓝,.52,9);
                        }
                    } else {
                        var 弹=起点.lerp(终,u);
                        var 尾=起点.lerp(终,max(0,u-.26));
                        var 弹光=播放.首发光;
                        double 亮=min(1,sin(PI*u)*4),粗=弹光.尺度(路.初始())*sqrt(发.量())*播放.缩放;
                        画.带(尾,弹,Vec3.ZERO,法,.035*粗,亮*.66*弹光.光强(),魔力光绘.湛蓝);
                        画.带(尾,弹,Vec3.ZERO,法,.012*粗,亮*弹光.光强(),魔力光绘.银白);
                        弹光.光核(画,弹,.028*粗,亮);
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
                double 份额=星位.get(i).初始().份量();
                画板图元.弧(g,u,v,10,10,0,2*PI,0x8872cbea);
                画板图元.弧(g,u,v,10,10,-PI/2,2*PI*份额-PI/2,0xffffdf91);
            }
            画板图元.菱形(g,u,v,2,选==i?0xffffd884:0xfff6ffff);
        }
        g.pose().popPose();
    }
}
