package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.system.heartseed.魔力弹道;
import net.minecraft.world.phys.Vec3;
import static com.v2t.puellamagi.client.heartseed.魔力光绘.*;
import static java.lang.Math.*;

/** 物理截面决定光核宽度和面亮度。光晕占比随扩散增大，色相仍由玩家底色决定。 */
record 放出显影(double 光强,double 凝度,double 径比) {
    static 放出显影 读取(能量截面 面) {
        double 亮=魔力弹道.离体结构(面).相对亮度(魔力弹道.标准面密度);
        return new 放出显影(1+.45*tanh(log(亮)),(亮-1)/(亮+1),1/亮);
    }

    double 尺度(能量截面 面) {return 面.尺度()*径比;}

    /** 球体与光束共用芯径与色阶，扩散时保留明亮的主体，外缘才逐步淡出。 */
    private double 芯径(double 径) {return 径*(.64-.18*凝度);}
    private double 芯光() {return .58+.31*光强;}
    double 束根半径(double 径) {return 径*.6/sqrt(1+pow(径*.6/.22,2));}

    void 光核(魔力光绘 画,Vec3 点,double 径,double 强) {
        double 亮=强*光强;
        画.晕(点,径*2.65,.33*亮,湛蓝,.2,28);
        画.晕(点,径*1.48,.77*亮,湛蓝,.84,28);
        画.芯面(点,径,.82*亮,冰蓝);
        画.芯面(点,芯径(径),强*芯光(),银白);
        画.闪光(点,径*(1.85+.86*凝度),亮*.78);
    }

    void 束(魔力光绘 画,Vec3 从,Vec3 到,Vec3 法,double 径,double 时) {
        if(径<=0) return;
        double 根径=束根半径(径);
        var 根=法.scale(根径/径);
        // 从掌心向外展开，外晕与芯面共用同一个过渡截面，避免根部露出平截边。
        double 开展=min(.28,根径*1.65/max(从.distanceTo(到),1e-8));
        var 出=从.lerp(到,开展);
        束段(画,从,出,Vec3.ZERO,根,径);
        束段(画,出,到,根,法,径);
        // 同一条光路上流动的明暗，扫动时不在上一帧的位置留下额外线条。
        for(int i=0;i<4;i++) {
            double t=(时*.047+i*.25)%1;
            var p=从.lerp(到,t);
            画.晕(p,径*1.15,光强*.39*sin(PI*t),冰蓝,.28,12);
        }
        光核(画,到,径*1.15,.78);
    }

    private void 束段(魔力光绘 画,Vec3 从,Vec3 到,Vec3 根,Vec3 法,double 径) {
        画.带(从,到,根,法,径*2.8,光强*.32,湛蓝);
        画.带(从,到,根,法,径*1.48,光强*.63,湛蓝);
        画.芯带(从,到,根,法,径,光强*.82,冰蓝);
        画.芯带(从,到,根,法,芯径(径),芯光(),银白);
    }
}
