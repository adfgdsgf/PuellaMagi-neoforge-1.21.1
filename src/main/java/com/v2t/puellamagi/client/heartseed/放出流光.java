package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.network.packets.s2c.放出流光包;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.WeakHashMap;
import static java.lang.Math.*;
import static com.v2t.puellamagi.client.heartseed.魔力光绘.*;

public final class 放出流光 {
    private 放出流光() {}
    private record 帧(放出流光包 包,long 时刻,放出流光包 上帧) {}
    private static final WeakHashMap<Player,帧> 在场=new WeakHashMap<>();

    public static void 更新(放出流光包 包) {
        var 世界=Minecraft.getInstance().level;
        if(世界==null || !(世界.getEntity(包.来源()) instanceof Player 人)) return;
        var 旧=在场.remove(人);
        if(包.蓄力()>0 || !包.光路组().isEmpty())
            在场.put(人,new 帧(包,世界.getGameTime(),旧==null?包:旧.包()));
    }

    static boolean 可见(Player 人) {
        var 当前=在场.get(人);
        if(当前==null) return false;
        if(人.isAlive() && 人.level().getGameTime()-当前.时刻()<=12) return true;
        在场.remove(人);
        return false;
    }

    static void 绘制(魔力光绘 画,Player 人,Vec3 眼,float 帧间) {
        var 当前=在场.get(人);
        var 包=当前.包();
        画.调色(魔力底色.读取(人));
        var 前=人.getViewVector(帧间);
        var 右=Vec3.directionFromRotation(0,人.getViewYRot(帧间)+90);
        var 上=右.cross(前).normalize();
        var 手=人.getEyePosition(帧间).add(前.scale(.78)).add(上.scale(-.21))
                .add(右.scale(人.getMainArm()==HumanoidArm.LEFT?-.31:.31));
        double 时=人.tickCount+帧间;
        if(包.蓄力()>0) {
            double t=包.蓄力();
            画.晕(手,.12+.19*t,.7,冰蓝,.48,32);
            画.星芒(手,.045+.075*t,1);
            for(int i=0;i<12;i++) {
                double a=i*2.4+时*.13,r=(1-(时*.052+i/12.)%1)*.27;
                var p=手.add(右.scale(r*cos(a))).add(上.scale(r*sin(a)));
                画.晕(p,.018,1-r*3,银白,.8,9);
            }
            return;
        }
        // 把束根收进蓄力的光核，近距离看也不会露出带状网格的截边。
        画.晕(手,.24,.7,湛蓝,.55,32);
        画.星芒(手,.082,.9);
        var 旧=当前.上帧().光路组();
        for(int i=0;i<包.光路组().size();i++) {
            var 路=包.光路组().get(i);
            var 末=路.末端();
            if(旧.size()==包.光路组().size() && 旧.get(i).末端().distanceToSqr(末)<4)
                末=旧.get(i).末端().lerp(末,帧间);
            var 法=末.subtract(手).cross(眼.subtract(手)).normalize();
            if(法.lengthSqr()<.5) 法=右;
            double r=路.半径();
            var 根=法.scale(.35);
            画.带(手,末,根,法,3*r,.46,湛蓝);
            画.带(手,末,根,法,r,.88,冰蓝);
            画.带(手,末,根,法,.38*r,1,银白);
            画.星芒(末,r*1.4,.82);
            for(int k=0;k<4;k++) {
                var p=手.lerp(末,(时*.06+k*.25)%1);
                画.晕(p,r*1.6,.7,冰蓝,.28,12);
            }
        }
    }
}
