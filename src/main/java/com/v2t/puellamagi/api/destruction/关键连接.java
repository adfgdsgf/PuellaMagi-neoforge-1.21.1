package com.v2t.puellamagi.api.destruction;

import com.v2t.puellamagi.foundation.geometry.切割带;
import com.v2t.puellamagi.foundation.geometry.区间;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 服务端取眼位与身体中心作为功能锚点。未穿过要害截面的擦伤只结算原伤害。 */
public enum 关键连接 {
    头身, 躯干;

    public static Optional<关键连接> 判定(AABB box,double eyeY,切割带 blade,区间 span) {
        var center=box.getCenter();
        double upper=eyeY-center.y;
        if (!(upper>0) || eyeY>box.maxY) return Optional.empty();
        var n=blade.法线();
        double distance=blade.投影(center).subtract(center).dot(n);
        // 靠近眼位和靠近躯干中心的两段由锚点中分。身体核心上下对称，且不超过身体宽度。
        double core=Math.min(upper,Math.min(box.getXsize(),box.getZsize()))*.5;
        if (Math.abs(n.y)<1e-7) {
            if (Math.abs(distance)>1e-6 || !blade.横贯(box,center,span)) return Optional.empty();
            return Optional.of(躯干);
        }
        double y=distance/n.y;
        if (y < -core || y > upper) return Optional.empty();
        Vec3 crossing=center.add(0,y,0);
        if (!blade.横贯(box,crossing,span)) return Optional.empty();
        return Optional.of(y>core ? 头身 : 躯干);
    }
}
