package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.foundation.input.划动;
import com.v2t.puellamagi.foundation.geometry.切割带;
import com.v2t.puellamagi.foundation.geometry.区间;
import net.minecraft.world.phys.Vec3;

/** 斩击只负责把玩家的划动变成展开中的切割带，实体与方块共用带的几何。 */
public record 斩击体积(Vec3 起点, Vec3 前进, Vec3 延展, double 斜率, double 半深, double 半厚) {
    public static 斩击体积 创建(Vec3 origin, 划动 stroke, double maxAngle, double depth, double thickness) {
        var forward = stroke.中心方向();
        double yaw = Math.toRadians(stroke.起始偏航() + stroke.横移() * .5);
        var right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        var up = right.cross(forward).normalize();
        var axis = right.scale(Math.cos(stroke.倾角())).add(up.scale(Math.sin(stroke.倾角())));
        double halfAngle = Math.toRadians(Math.min(stroke.幅度(), maxAngle) * .5);
        return new 斩击体积(origin, forward, axis, Math.tan(halfAngle), depth, thickness);
    }

    public Vec3 中心(double distance) { return 起点.add(前进.scale(distance)); }

    public record 波前(切割带 刀面, double 半宽, Vec3 起点) {
        public 区间 跨度() { return new 区间(-半宽, 半宽); }
        public 区间 比例(区间 span) { return new 区间(span.左() / 半宽, span.右() / 半宽); }
        public 区间 展开(区间 ratio) { return new 区间(ratio.左() * 半宽, ratio.右() * 半宽); }
    }

    public 波前 截面(double distance) {
        return new 波前(new 切割带(中心(distance), 延展, 前进, 半深, 半厚), distance * 斜率, 起点);
    }
}
