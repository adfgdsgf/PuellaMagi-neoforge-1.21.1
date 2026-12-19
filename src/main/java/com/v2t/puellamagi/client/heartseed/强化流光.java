package com.v2t.puellamagi.client.heartseed;

import com.mojang.blaze3d.systems.RenderSystem;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import static com.v2t.puellamagi.client.heartseed.魔力光绘.*;
import static com.v2t.puellamagi.system.heartseed.enhance.强化分配.部位.*;
import static java.lang.Math.*;

/** 按供能区域绘制。持续流取自投入，短促亮度取自接触和受力，二者不反写玩法。 */
final class 强化流光 {
    private 强化流光() {}

    static 强化反馈 可见(Player player, RenderLevelStageEvent event) {
        var 迹=强化反馈.读取(player);
        if(迹==null || !player.isAlive() || player.isInvisible() || player.isSpectator() || player.isSleeping()) return null;
        if(player==Minecraft.getInstance().player && 客户端复刻管理器.是否分身回放模式()) return null;
        if(player.distanceToSqr(event.getCamera().getPosition())>40*40
                || !event.getFrustum().isVisible(player.getBoundingBox().inflate(.8))) return null;
        return 迹;
    }

    static void 绘制(魔力光绘 画,Player 人,强化反馈 迹,Camera 镜头) {
        float 帧=镜头.getPartialTickTime();
        var 视=丝线挂点.取景(人,镜头,帧);
        double 时=人.tickCount+帧;
        var 状态=迹.显影();
        double 臂=亮度(状态.强度(双臂,时)),腿=亮度(状态.强度(双腿,时)),身=亮度(状态.强度(躯干,时));
        double 支撑=迹.支撑(帧),切换=迹.汇入(帧);
        var 底=人.getPosition(帧);
        double 高=人.getBbHeight(),宽=人.getBbWidth();
        var 胸=底.add(0,高*.68,0);
        int 惯用=人.getMainArm()==HumanoidArm.RIGHT?1:-1;
        if(视.local()) {
            近景(画,视,时,惯用,臂,腿,身,迹);
            return;
        }
        var 右=视.right();
        var 前=视.forward();
        if(身>0) {
            星雾(画,胸.add(0,-高*.075,0),右,前,宽*.76,高*.26,时,身,迹.受击()+.36*切换,Vec3.ZERO);
            if(迹.受击()>.015) {
                var 向=迹.来向().lengthSqr()>0?迹.来向():前;
                var 横=向.cross(new Vec3(0,1,0)).normalize();
                if(横.lengthSqr()==0) 横=右;
                var 点=胸.add(向.scale(宽*.66));
                var 纵=向.cross(横);
                double 半径=宽*迹.余波(帧);
                for(int j=0;j<23;j++){
                    double a=j*2.39996;
                    var 落点=点.add(横.scale(半径*cos(a))).add(纵.scale(半径*sin(a)));
                    星屑(画,落点,.018+.022*乱序(j),迹.受击()*身*2.2,乱序(j+17));
                }
            }
        }
        for(int 侧=-1;侧<=1;侧+=2) {
            double 步=sin(人.walkAnimation.position(帧)*.6662)*人.walkAnimation.speed(帧)*侧;
            if(臂>0) {
                double 挥=侧==惯用?sin(PI*人.getAttackAnim(帧)):0;
                var 掌=迹.关节(0,侧,底,视.手掌(侧).add(前.scale(挥*.42+步*.15)));
                var 肩=迹.关节(1,侧,底,胸.add(右.scale(侧*宽*.47)).add(0,.09,0));
                double 力=侧==惯用?迹.施力(帧):0;
                星雾(画,掌.lerp(肩,.12),右,前,宽*.325,高*.174,时+侧*23,臂,力+挥*.23+切换*.42,Vec3.ZERO);
            }
            if(腿>0) {
                var 足=迹.关节(2,侧,底,底.add(右.scale(侧*宽*.25)).add(前.scale(步*高*.26)).add(0,高*(.055+.1*abs(步)),0));
                星雾(画,足.add(0,.08,0),右,前,宽*.34,高*.175,时+侧*31,腿,支撑+.42*切换,Vec3.ZERO);
            }
        }
        冠光(画,底,右,前,高,时,min(臂,min(身,腿)));
        if(强化反馈.飞行(人)) {
            var 风=迹.速度().scale(-1.55);
            星雾(画,胸.add(0,-.35,0).subtract(前.scale(.19)),右,前,宽*.93,高*.55,时,.66,min(.65,风.length()),风);
        }
    }

    static void 预览(魔力光绘 画,强化过渡 方案,double 时) {
        var 右=new Vec3(1,0,0);
        var 前=new Vec3(0,0,1);
        double 脉冲=.18+.32*方案.余辉(时);
        for(int 侧=-1;侧<=1;侧+=2) {
            if(方案.强度(双臂,时)>.01) 星雾(画,new Vec3(侧*.24,.86,0),右,前,.19,.32,时+侧*23,亮度(方案.强度(双臂,时)),脉冲,Vec3.ZERO);
            if(方案.强度(双腿,时)>.01) 星雾(画,new Vec3(侧*.08,.15,0),右,前,.18,.33,时+侧*31,亮度(方案.强度(双腿,时)),脉冲,Vec3.ZERO);
        }
        冠光(画,Vec3.ZERO,右,前,1.875,时,亮度(min(方案.强度(躯干,时),min(方案.强度(双臂,时),方案.强度(双腿,时)))));
        if(方案.强度(躯干,时)>.01) 星雾(画,new Vec3(0,1.08,0),右,前,.32,.43,时,亮度(方案.强度(躯干,时)),脉冲,Vec3.ZERO);
    }

    /** 稀疏反光停在轮廓两侧，不在五官前方堆光。 */
    private static void 冠光(魔力光绘 画,Vec3 底,Vec3 右,Vec3 前,double 高,double 时,double 亮) {
        if(亮<=0) return;
        for(int i=0;i<10;i++) {
            double 进=周期(时*.019+乱序(i));
            double 侧=(i%2==0?-1:1)*(.164+.032*sin(i+进*PI));
            var 点=底.add(右.scale(侧*高)).add(前.scale(-高*.035)).add(0,高*(.65+进*.36),0);
            星屑(画,点,高*(.006+.009*乱序(i+14)),亮*.85*pow(sin(PI*进),3),乱序(i+20));
        }
    }

    private static double 亮度(double 强度) {return 强度/(强度+1.55);}

    /** 第一人称沿镜头边缘投影，避免近处的身体遮挡准星。 */
    private static void 近景(魔力光绘 画,丝线挂点.视角 视,double 时,int 惯用,double 臂,double 腿,double 身,强化反馈 迹) {
        var 投影=RenderSystem.getProjectionMatrix();
        double 距=.33,高=距/abs(投影.m11()),宽=距/abs(投影.m00());
        var 中=视.origin().add(视.forward().scale(距));
        for(int 侧=-1;侧<=1;侧+=2) {
            double 动=侧==惯用?迹.施力(视.partial())+.18*sin(PI*视.p().getAttackAnim(视.partial())):0;
            double 受=迹.受击()*(1+侧*视.right().dot(迹.来向()));
            double 亮=臂*动+腿*迹.支撑(视.partial())*.37+身*受+max(身,max(臂,腿))*迹.汇入(视.partial())*.45;
            if(亮<.02) continue;
            var 端=中.add(视.right().scale(侧*宽*.82)).subtract(视.up().scale(高*.78));
            for(int i=0;i<12;i++) {
                double 进=周期(时*.047+i*.618);
                var 点=端.add(视.right().scale(侧*宽*(乱序(i)*.36-.21))).add(视.up().scale(高*(进*.42-.18)));
                星屑(画,点,高*(.011+.019*乱序(i+12)),亮*sin(进*PI),乱序(i+27));
            }
        }
    }

    private static double 周期(double t) {return t-floor(t);}
    private static double 乱序(int i) {return 周期(sin(i*78.233+12.9898)*43758.5453);}

    /** 每颗微光在自己的时段内浮现、漂移和熄灭。重心在受力处，外缘稀疏。 */
    private static void 星雾(魔力光绘 画,Vec3 中,Vec3 横,Vec3 纵,double 径,double 高,double 时,double 亮,double 力,Vec3 尾) {
        double 能量=亮*(1+.88*力);
        画.晕(中,径*1.6,.32*能量,湛蓝,.41,16);
        画.晕(中,径*.84,.36*能量,冰蓝,.32,12);
        for(int i=0;i<28;i++){
            double 相=乱序(i);
            double 进=周期(时*(.016+.026*乱序(i+29))+相);
            double 淡=sin(PI*进);
            double 角=i*2.39996+.87*进+.25*sin(时*.065+i);
            double 距=径*(.36+乱序(i+75)*(.91+.27*力)+.47*进);
            var 点=中.add(横.scale(cos(角)*距)).add(纵.scale(sin(角)*距))
                    .add(0,(进-.29)*高*(.82+相),0).add(尾.scale(进*进));
            double 类=乱序(i+54);
            double 大小=min(径,.26)*(.047+.106*pow(相,3))*(1+.3*力);
            double 光=能量*淡*淡*(.76+.24*cos(时*.29+i));
            if(i%4==0) 画.晕(点,径*.51,光*.19,类>.5?紫:冰蓝,.3,8);
            星屑(画,点,大小,光,类);
        }
    }

    private static void 星屑(魔力光绘 画,Vec3 点,double 大小,double 光,double 类) {
        if(光<.018) return;
        int 色=类<.16?0xffcd88:类<.43?0xa9a0ff:冰蓝;
        画.晕(点,大小*3.1,.43*光,色,.3,8);
        画.晕(点,大小*.89,光*1.42,色,.81,6);
        画.晕(点,大小*.5,光*2.12,银白,.71,5);
        if(类>.83) 画.闪光(点,大小*(1.6+1.7*光),光*1.54);
    }
}
