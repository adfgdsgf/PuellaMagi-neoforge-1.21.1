package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.animation.阻尼跟随;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** 一份雾有同一个运动轨迹。游离的雾和表面显影按抵达程度交接，不修改作品或计费。 */
final class 雾团过渡 {
    private final 阻尼跟随[] 运动=new 阻尼跟随[魔力分布.份数];
    private final Vec3[] 位置=new Vec3[运动.length];
    private final double[] 贴合=new double[运动.length],大小=new double[运动.length];
    private long 版本;

    double 贴合(int i) {return 贴合[i];}
    long 版本() {return 版本;}

    void 推进(int i,Vec3 起点,Vec3 目标,double 秒,double 单位,boolean 落下,boolean 定形,boolean 握住) {
        if(运动[i]==null) 运动[i]=new 阻尼跟随(起点);
        boolean 自由=!落下 && !定形 && !握住;
        double 跟手=握住?43:自由?8:23;
        double 衰减=落下?12+(跟手-12)*贴合[i]:跟手;
        var 现=运动[i].推进(目标,秒,衰减,自由?9:落下?7:12);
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
        double 径=半径*(1+(1-比)*(定形?1:2));
        大小[i]+=(径-大小[i])*-expm1(-秒*(握住?28:16));
    }

    void 显示(工坊光绘.云 云,int i,boolean 近,double 亮,boolean 显影) {
        double 雾光=显影?1-.74*贴合[i]:1;
        云.落点(位置[i],大小[i],i,贴合[i],近,亮*雾光);
    }
}
