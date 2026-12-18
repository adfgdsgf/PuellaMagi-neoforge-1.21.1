package com.v2t.puellamagi.foundation.input;

import net.minecraft.util.Mth;

/** 在中央为鼠标保留细调行程；接近边缘时镜头逐渐接管剩余转角。 */
public final class 精瞄取景 {
    private 精瞄取景() {}

    public static double 跟随(划动 stroke,float yaw,float pitch,double verticalFov,double aspect) {
        double halfY=Math.clamp(verticalFov*.5,1,89);
        double halfX=Math.toDegrees(Math.atan(Math.tan(Math.toRadians(halfY))*Math.max(.1,aspect)));
        double dx=Mth.wrapDegrees(stroke.结束偏航()-yaw)*Math.cos(Math.toRadians(pitch))/halfX;
        double dy=(stroke.结束俯仰()-pitch)/halfY;
        double r=Math.clamp(Math.hypot(dx,dy)/.85,0,1);
        return .3+.7*r*r*(3-2*r);
    }
}
