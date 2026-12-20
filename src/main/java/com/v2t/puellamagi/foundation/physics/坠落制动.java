package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 从落差估算触地速度，只消除超过安全速度的部分。剩余速度再换算回等效落差。 */
public record 坠落制动(double 落差, double 安全落差) {
    public 坠落制动 {
        if (!(落差 >= 0 && 安全落差 >= 0 && Double.isFinite(落差 + 安全落差)))
            throw new IllegalArgumentException("落差必须为有限非负数");
    }

    public 速度修正 速度需求(double 重力) {
        double 加速度 = Math.max(0, 重力);
        return new 速度修正(new Vec3(0, -Math.sqrt(2 * 加速度 * 落差), 0),
                new Vec3(0, -Math.sqrt(2 * 加速度 * Math.min(落差, 安全落差)), 0));
    }

    /** 法向动能的剩余比例。逆向弹出不增加本次落差。 */
    public static double 按余速(double 落距,double 入速,double 末速) {
        if(入速<=0 || 末速>=入速) return 落距;
        double 比=Math.max(0,末速)/入速;
        return 落距*比*比;
    }

    public double 剩余落差(double 制动比例) {
        if (落差 <= 安全落差 || 制动比例 <= 0) return 落差;
        if (制动比例 >= 1) return 安全落差;
        double 根 = Math.sqrt(落差);
        double 剩余 = 根 + (Math.sqrt(安全落差) - 根) * 制动比例;
        return 剩余 * 剩余;
    }
}
