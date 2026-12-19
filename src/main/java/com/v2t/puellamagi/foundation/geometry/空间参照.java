package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 以物体中心为原点，局部 +X 朝左，+Y 朝上，+Z 朝前。角度沿用世界中的偏航与俯仰。 */
public record 空间参照(Vec3 中心, Vec3 半轴, float 偏航, float 俯仰) {
    public static 空间参照 取自(AABB 边界, float 朝向) {
        return new 空间参照(边界.getCenter(),
                new Vec3(边界.getXsize(),边界.getYsize(),边界.getZsize()).scale(.5),朝向,0);
    }

    public AABB 局部边界() { return new AABB(半轴.reverse(),半轴); }

    public Vec3 转到世界(Vec3 向量) {
        return 向量.xRot((float)-Math.toRadians(俯仰)).yRot((float)-Math.toRadians(偏航));
    }

    public Vec3 转到局部(Vec3 向量) {
        return 向量.yRot((float)Math.toRadians(偏航)).xRot((float)Math.toRadians(俯仰));
    }

    /** 盒内按比例定位，越过表面后保留实际间距。这样大、小物体都能复用同一个落点。 */
    public Vec3 记录(Vec3 局部) {
        return new Vec3(归一(局部.x,半轴.x),归一(局部.y,半轴.y),归一(局部.z,半轴.z));
    }

    public Vec3 还原(Vec3 相对点) {
        return new Vec3(展开(相对点.x,半轴.x),展开(相对点.y,半轴.y),展开(相对点.z,半轴.z));
    }

    private static double 归一(double 值, double 半长) {
        if (半长>0 && Math.abs(值)<=半长) return 值/半长;
        return 值==0 ? 0 : Math.copySign(1+Math.abs(值)-半长,值);
    }

    private static double 展开(double 值, double 半长) {
        return Math.abs(值)<=1 ? 值*半长 : Math.copySign(半长+Math.abs(值)-1,值);
    }
}
