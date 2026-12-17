package com.v2t.puellamagi.client.heartseed;

import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** 局部负 Y 指向手肘。腕部截面与缠丝共用超椭圆，受力方向决定哪一侧是出线面。 */
record 掌部接触(double 半宽, double 半厚) {
    private static final double 间隙 = .52, 外径 = 1.13;

    double 腕位() { return -min(半宽, 半厚); }

    double 引出角(Vec3 toward) {
        return atan2(toward.z / (半厚 + 间隙), toward.x / (半宽 + 间隙));
    }

    Vec3 截面(double angle, double y, double ripple) {
        double c = cos(angle), s = sin(angle);
        double r = (外径 + ripple) / cbrt(abs(c*c*c) + abs(s*s*s));
        return new Vec3((半宽 + 间隙) * r * c, y, (半厚 + 间隙) * r * s);
    }
}
