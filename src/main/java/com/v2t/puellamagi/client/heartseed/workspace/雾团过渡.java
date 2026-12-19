package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.animation.阻尼跟随;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.client.surface.光幕;
import java.util.Arrays;
import static java.lang.Math.*;

/** 一份雾有同一个运动轨迹。游离的雾和表面显影按抵达程度交接，不修改作品或计费。 */
final class 雾团过渡 {
    private 阻尼跟随[] 运动=new 阻尼跟随[魔力分布.份数];
    private Vec3[] 位置=new Vec3[运动.length];
    private double[] 操控=new double[运动.length],贴合=new double[运动.length],核径=new double[运动.length],晕径=new double[运动.length];
    private long 版本;

    private int 已用;

    void 准备(int 数量) {
        if(数量>运动.length) {
            int 长度=max(数量,运动.length*2);
            运动=Arrays.copyOf(运动,长度);
            位置=Arrays.copyOf(位置,长度);
            操控=Arrays.copyOf(操控,长度);
            贴合=Arrays.copyOf(贴合,长度);
            核径=Arrays.copyOf(核径,长度);
            晕径=Arrays.copyOf(晕径,长度);
        }
        if(数量<已用) {
            Arrays.fill(运动,数量,已用,null);
            Arrays.fill(位置,数量,已用,null);
            Arrays.fill(操控,数量,已用,0);
            Arrays.fill(贴合,数量,已用,0);
            Arrays.fill(核径,数量,已用,0);
            Arrays.fill(晕径,数量,已用,0);
        }
        已用=数量;
    }

    double 贴合(int i) {return 贴合[i];}
    long 版本() {return 版本;}

    void 推进(int i,Vec3 起点,Vec3 目标,double 秒,double 单位,boolean 落下,boolean 握住) {
        if(运动[i]==null) 运动[i]=new 阻尼跟随(起点);
        // 交接时逐渐卸去抓取的响应。高速松手时，残余速度仍由原来的阻尼接住。
        操控[i]=握住?1:操控[i]*exp(-秒*7);
        double 跟手=(落下?23:4.6)*(1-操控[i])+43*操控[i];
        double 衰减=落下?12+(跟手-12)*贴合[i]:跟手;
        double 频率=落下?7:3.4;
        var 现=运动[i].推进(目标,秒,衰减,频率+(12-频率)*操控[i]);
        double 半径=魔力分布.扩散半径*单位;
        // 贴合从靠近目标表面开始。转身和移幕不会把已附着的雾再次揭开。
        double 接近=落下?exp(-现.distanceToSqr(目标)/(4*半径*半径)):0;
        double 期望=落下?max(接近,贴合[i]):0;
        double 比=贴合[i]+(期望-贴合[i])*-expm1(-秒*(落下?10:16));
        if(比>.998 && 落下) 比=1;
        if(比<.002 && !落下) 比=0;
        if(贴合[i]!=比) 版本++;
        贴合[i]=比;
        位置[i]=现;
        // 魔力的实际扩散范围决定实心部分。外沿随贴合程度收束。
        double 跟随=-expm1(-秒*(握住?28:16));
        核径[i]+=(半径-核径[i])*跟随;
        晕径[i]+=(半径*(1+(1-比)*2)-晕径[i])*跟随;
    }

    /** 在另一个基座重放同一帧，连拖动时的弹性与微动也共用。 */
    void 映现(工坊光绘.云 云,int i,double 提示,double 贡献,float 浓度,光幕 原,光幕 至) {
        var 点=至.世界(原.局部(位置[i]));
        double 比=至.单位()/原.单位();
        云.落点(点,核径[i]*比,晕径[i]*比,提示,贡献*(1-贴合[i]),浓度);
    }

    void 显示(工坊光绘.云 云,int i,double 近,double 贡献,float 浓度,boolean 显影) {
        // 落到模型的部分由表面接管，避免同一份魔力叠亮两次。
        云.落点(位置[i],核径[i],晕径[i],近,贡献*(显影?1-贴合[i]:1),浓度);
    }
}
