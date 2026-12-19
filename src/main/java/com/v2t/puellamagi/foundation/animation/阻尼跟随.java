package com.v2t.puellamagi.foundation.animation;

import net.minecraft.world.phys.Vec3;

/** 欠阻尼运动的解析步进。目标突然改变时继承当前速度，同一固定目标下结果与帧率无关。 */
public final class 阻尼跟随 {
    private Vec3 位置,速度=Vec3.ZERO;
    public 阻尼跟随(Vec3 起点) { 位置=起点; }

    public Vec3 推进(Vec3 目标,double 秒,double 衰减,double 角频率) {
        if(秒<=0) return 位置;
        double t=角频率*秒,衰= Math.exp(-衰减*秒);
        double a=Math.cos(t)*衰,b=Math.sin(t)*衰/角频率;
        var 差=位置.subtract(目标);
        位置=目标.add(差.scale(a+衰减*b)).add(速度.scale(b));
        速度=速度.scale(a-衰减*b).subtract(差.scale((衰减*衰减+角频率*角频率)*b));
        return 位置;
    }
}
