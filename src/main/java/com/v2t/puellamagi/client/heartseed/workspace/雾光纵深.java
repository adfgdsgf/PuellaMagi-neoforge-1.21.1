package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.geometry.球组;
import net.minecraft.world.phys.Vec3;

/** 用同一团雾的前后表面作为明暗参照。计入厚度，近乎正对的薄面不会因视角微变而翻色。 */
record 雾光纵深(double 近,double 远) {
    static 雾光纵深 测量(空间取景 视,Vec3 中心,球组 形) {
        double 基点=中心.subtract(视.眼()).dot(视.前());
        double 前=Double.POSITIVE_INFINITY,后=Double.NEGATIVE_INFINITY;
        for(var 球:形.各球()) {
            double 深=基点+球.偏移().dot(视.前());
            前=Math.min(前,深-球.半径());
            后=Math.max(后,深+球.半径());
        }
        return new 雾光纵深(前,后);
    }

    double 近度(double 深) {
        return Math.clamp((远-深)/(远-近),0,1);
    }
}
