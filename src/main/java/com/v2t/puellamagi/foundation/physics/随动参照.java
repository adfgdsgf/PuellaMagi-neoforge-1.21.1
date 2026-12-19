package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 在移动坐标系中修正相对运动。原点的平移只继承一次，脱离参照后保留世界速度。 */
public final class 随动参照 {
    private Vec3 上次;
    private Vec3 继承=Vec3.ZERO;

    public void 重置(Vec3 原点) {
        上次=原点;
        继承=Vec3.ZERO;
    }

    public Vec3 驱动(位置追随 推力,Vec3 原点,Vec3 位置,Vec3 速度,Vec3 目标) {
        if(上次==null) 重置(原点);
        var 位移=原点.subtract(上次);
        上次=原点;
        var 相对=推力.驱动(位置.add(位移),速度.subtract(继承),目标);
        继承=位移;
        var 世界速度=相对.add(位移);
        return 世界速度.lengthSqr()<=推力.巡航速度()*推力.巡航速度()
                ? 世界速度 : 世界速度.normalize().scale(推力.巡航速度());
    }
}
