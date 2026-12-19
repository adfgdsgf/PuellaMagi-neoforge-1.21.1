package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.试样册;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵.动作;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;

import static com.v2t.puellamagi.client.heartseed.workspace.样品光绘.*;
import static com.v2t.puellamagi.client.heartseed.workspace.工坊幕.*;
import com.v2t.puellamagi.client.heartseed.workspace.工坊操纵.手势;
import static com.v2t.puellamagi.client.heartseed.workspace.工坊操纵.书页.*;
import static java.lang.Math.*;

final class 光幕工具条 {
    private final 悬浮书页.绘制 画;
    private final 工坊幕 名;
    private final 工坊操纵 手;
    private final double 时;
    光幕工具条(悬浮书页.绘制 画,工坊幕 名,工坊操纵 手,double 时) {
        this.画=画;this.名=名;this.手=手;this.时=时;
    }

    private boolean 位于(double x,double y,double w,double h) {
        return 手!=null && !手.悬于空间() && 手.悬停!=null && 手.悬停.名()==名 && 手.悬停.命中().位于(x,y,w,h);
    }

    static void 笔尖(悬浮书页.绘制 画,double x,double y,double r) {
        画.弧(x,y,r+.75,r+.75,0,TAU,0x091434,.85);
        画.弧(x,y,r,r,0,TAU,雪,.9);
        for(int i=0;i<4;i++) {
            double a=i*PI/2;
            画.弧(x,y,r,r,a-.28,a+.28,金,1);
            画.星(x+r*cos(a),y+r*sin(a),min(1.65,r*.27),蓝);
        }
    }

    /** 锁住落点，光点向心或离心流动。笔圈表示范围，光迹由笔下实际的局部强度变化驱动。 */
    static void 聚散(悬浮书页.绘制 画,double x,double y,double r,double 时,double 量) {
        if(量==0) return;
        double 强=sqrt(abs(量));
        int 色=量>0?金:蓝;
        for(int i=0;i<5;i++) {
            double 起=时+i/5d;
            double t=起-floor(起);
            double 径=r*(量>0?1-t:t),角=i*TAU/5+时*.65;
            double 亮=sin(PI*t)*强;
            double u=x+径*cos(角),v=y+径*sin(角);
            画.光(u,v,r*.34,色,亮*.65);
            画.星(u,v,min(2.6,r*.33)*亮,雪);
        }
    }

    void 标题(double 投入) {
        int 色=名==塑造?蓝:0xd1b2ff;
        boolean 近=位于(0,-95,名.半宽,16);
        for(int 边:new int[]{-1,1}) {
            boolean 指引=名==塑造 && 边<0 && 手!=null;
            画.线(22*边,-97,指引?-57:(名.半宽-28)*边,-97,色,.57);
            if(指引) {
                boolean 热=位于(-77,-97,19,12) && 手.使用==null;
                if(热) 手.按钮=()->手.翻至(手.在页(操作)?创作:操作);
                画.光(-77,-97,18,蓝,热?.55:.2);
                画.名(手.在页(操作)?"mana_space.back":"mana_space.guide",-77,-97,热?雪:金);
            }
            画.星(22*边,-97,2.1,金);
            for(int i=0;i<3;i++) 画.星(边*(名.半宽-25+i*4),-96+i*4,2.1-.45*i,雪);
        }
        画.字(Component.translatable(名==塑造?"mana_space.shape":"mana_space.self").getString(),0,-97,近?雪:0xd8f7ff,1.24);
        if(名==塑造 && (手==null || !手.翻开())) return;
        for(int s:new int[]{1,-1}) {
            画.星(s*(名.半宽-10),74,3.2,金);
            画.星(s*(名.半宽-6),-8,3.6,色);
        }
        if (名==对象) {
            画.弧(0,64,32,6,0,TAU,蓝,.68);
            旋转弧(画,0,位于(0,87,39,13));
            画.弧(0,64,37,8,0,TAU,紫,.35);
            if(投入>.001) {
                double 终=PI/2+TAU*投入;
                画.弧(0,64,37,8,PI/2,终,金,1);
                画.星(cos(终)*37,64+8*sin(终),3,金);
            }
            for(int i=0;i<4;i++) 画.星(cos(时+i*PI/2)*32,64+6*sin(时+i*PI/2),1.6,雪);
        }
    }

    static void 掌上星饰(悬浮书页.绘制 画,工坊操纵 手) {
        boolean 近=手.悬于空间() && 手.悬停.命中().位于(-46,90,10,10);
        旋转弧(画,0,!近 && 手.悬于空间() && 手.悬停.点().y>=79);
        画.光(-46,90,12,蓝,近?.7:.35);
        画.星(-46,90,近?6:4,金);
        if(近 && 手.使用==null) 手.按钮=()->手.翻至(作品);
    }

    static void 旋转弧(悬浮书页.绘制 画,double x,boolean 热) {
        double k=热?1:.68;
        画.弧(x,89,29,5,0,PI,热?蓝:紫,k);
        画.星(x,94,热?4.3:3.1,金);
        for(int s:new int[]{-1,1}) {
            画.线(x+29*s,89,x+23*s,86,雪,k);
            画.线(x+29*s,89,x+24*s,93,雪,k);
        }
    }

    private void 书目(int x,工具纹章 标,String 键,boolean 可用,double 进度,Runnable 事件) {
        double y=64-.0026*x*x;
        boolean 亮=手.在页(作品) && 位于(x,y-8,20,18) && 可用;
        if (亮) 手.按钮=事件;
        画.字(Component.translatable(键).getString(),x*进度,y-5*(1-进度),!可用?0x62728b:亮?雪:0xd4f6ff,进度);
        标.绘制(画,x*进度,y-17,9*进度,亮?金:蓝,亮,可用,时);
    }

    private void 星饰() {
        boolean 近=位于(0,94,18,17) && 手.使用==null;
        if(近) 手.按钮=()->{手.翻至(手.在页(作品)?创作:作品);};
        double 光=近?1:.72+.12*sin(时*2.2);
        画.光(0,94,23,蓝,.31*光);
        for(int s:new int[]{-1,1}) {
            double x=0,y=101;
            for(int i=1;i<=42;i++) {
                double t=i/42d,下=101-18*t-4*sin(t*PI),横=s*111*t;
                画.线(x,y,横,下,金,(1-t*.8)*光);
                画.线(x,y+2.8,横,下+2.8,蓝,(1-t)*光*.64);
                x=横;y=下;
            }
            画.星(s*28,94,2.3,金);
            画.星(s*63,87,1.5,蓝);
            for(int k=0;k<3;k++) {
                double a=7+k*5,b=22+k*9;
                for(int 翼:new int[]{1,-1}) {
                    double 横=s*a,纵=99-k*1.7;
                    for(int i=1;i<=14;i++) {
                        double t=i/14d;
                        double u=s*(a+(b-a)*t);
                        double v=99-k*1.7-(18-k*3)*t*t-(4+翼*1.7)*sin(PI*t);
                        画.线(横,纵,u,v,翼>0?金:蓝,光*(.96-.4*t));
                        横=u;纵=v;
                    }
                }
                画.星(s*b,81+k*1.3,1.7,雪);
            }
            画.线(0,79,s*10,93,金,光);
            画.线(s*10,93,0,108,金,光);
        }
        画.星(0,93,近?10:7,近?金:蓝);
        if(近) 画.名(手.在页(作品)?"mana_space.back":"mana_space.archive",0,手.在页(作品)?107:71,雪);
    }

    void 内容(试样册.目录 册,double 进度) {
        if (手==null) return;
        if(手.使用==手势.切分 && 手.悬停!=null && 手.悬停.名()==名 && 手.刀面()==名) {
            var a=手.刀起();var b=手.悬停.点();
            画.线(a.x,a.y,b.x,b.y,雪,.75);
            画.星(a.x,a.y,3,蓝);画.星(b.x,b.y,5,金);
        }
        if(名!=塑造) return;
        星饰();
        if(!手.翻开()) {
            for(int s:new int[]{-1,1}) {
                boolean 热=位于(62*s,90,39,12) && !手.悬于空间();
                旋转弧(画,62*s,热);
                if(热 && 手.使用==null) 画.名(手.掌上()?"mana_space.project":"mana_space.palm",62*s,71,雪);
            }
        }
        if(手.在页(操作)) {
            if(进度>.1) 指引(进度);
            return;
        }
        if(进度>.1 && 手.在页(作品)) {
            书目(-88,工具纹章.撤回,"mana_space.undo",册.可撤回(),进度,()->{手.发送(动作.撤回,0);手.翻至(创作);});
            书目(-44,工具纹章.还原,"mana_space.restore",true,进度,()->手.发送(动作.还原,0));
            书目(0,工具纹章.新建,"mana_space.new",true,进度,()->手.发送(动作.新建,0));
            书目(44,工具纹章.保存,"mana_space.save",true,进度,()->手.发送(动作.保存,0));
            书目(88,工具纹章.预设,"mana_space.back",true,进度,()->手.翻至(创作));
            if(进度>.52 && 手.在页(作品)) 书签(册);
        }
    }

    private void 指引(double 进度) {
        double 偏=(1-进度)*12;
        画.底(0,0,111,80,0x070d28,.52*进度);
        画.线(-50,-72+偏,-50,64+偏,蓝,.35*进度);
        for(int i=0;i<11;i++) {
            double y=-69+13.6*i+偏;
            String 键="mana_space.guide."+i;
            画.星(-50,y,i%3==0?2.9:1.7,i%3==0?金:蓝);
            画.行(键+".key",-103,y,金,进度*1.15,47);
            画.行(键,-42,y,雪,进度*1.17,149);
        }
    }

    private void 书签(试样册.目录 册) {
        if(手.使用!=null) return;
        if(Util.getMillis()>=手.确认至) 手.待删=0;
        if(册.列表().isEmpty()) 画.名("mana_space.empty",0,-20,雪);
        for(int i=0;i<册.列表().size();i++) {
            var 页=册.列表().get(i);
            int x=-84+56*i,y=-30;
            boolean 亮=位于(x,y+5,24,30),删=位于(x+19,y-20,8,8);
            if(亮) 手.按钮=()->手.发送(动作.载入,页.编号());
            画.底(x,y,22,22,0x071535,.93);
            画.弧(x,y,22,22,0,TAU,亮?金:紫,.95);
            画.弧(x,y,24,24,时+i,时+i+PI,蓝,.84);
            画.字("#"+页.编号(),x,y+32,亮?雪:0xd1e9ff,1);
            if(页.轮廓().光幕().isPresent()) {
                var 图=页.轮廓().光幕().get();
                var 形=图.塑造视角().旋转();
                var 身=图.视角().旋转();
                for(var v:图.雾().各份()) {
                    var 点=(v.所属()==塑造.区域?形:身).transform(v.点().toVector3f());
                    画.光(x+点.x*.16,y+点.y*.16,3.3,v.所属()==塑造.区域?蓝:金,.19*v.份额());
                }
            } else 画.名("mana_space.sketch",x,y,蓝);
            boolean 确认=手.待删==页.编号();
            (确认?工具纹章.确认:工具纹章.移除).绘制(画,x+19,y-20,6,确认?0xff9588:0xd6e9ff,删,true,时);
            if(删) 手.按钮=()->{
                if(手.待删==页.编号() && Util.getMillis()<手.确认至) 手.发送(动作.删除,页.编号());
                else { 手.待删=页.编号();手.确认至=Util.getMillis()+2500; }
            };
        }
        if(册.总页()>1) {
            画.字(册.页码()+" / "+册.总页(),0,19,雪,1);
            for(int s:new int[]{-1,1}) {
                boolean 亮=位于(s*34,19,11,10);
                boolean 可翻=s<0?册.页码()>1:册.页码()<册.总页();
                (s<0?工具纹章.上一页:工具纹章.下一页).绘制(画,s*34,19,7,蓝,亮,可翻,时);
                if(亮 && 可翻) 手.按钮=()->手.发送(动作.翻页,s);
            }
        }
    }
}
