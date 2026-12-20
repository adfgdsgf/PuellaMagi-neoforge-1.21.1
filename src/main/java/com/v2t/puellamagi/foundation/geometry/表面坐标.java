package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 记录碰撞箱表面相对躯干的方向与高度。转身后沿同一方向重新落到轴对齐的箱面上。 */
public final class 表面坐标 {
    private 表面坐标() {}

    public static Vec3 命中(Entity target, Vec3 eye, Vec3 end, Vec3 near) {
        return 命中(target.getBoundingBox(),朝向(target,1),eye,end,near);
    }

    static Vec3 命中(AABB box, float yaw, Vec3 eye, Vec3 end, Vec3 near) {
        // 放宽的选取框只负责发现候选。擦边时才把最近点投回实际碰撞箱。
        var hit = (box.contains(eye) ? box.clip(end,eye) : box.clip(eye,end)).orElse(near);
        var d = hit.subtract(box.getCenter());
        double x = 比例(d.x,box.getXsize()), z = 比例(d.z,box.getZsize());
        double scale = Math.max(Math.abs(x),Math.abs(z));
        var flat = new Vec3(x,0,z);
        if (scale>0) flat = flat.scale(scale/flat.length());
        return 旋转(flat,yaw).add(0,比例(d.y,box.getYsize()),0);
    }

    private static Vec3 旋转(Vec3 d,float yaw) {
        double cos=Math.cos(yaw), sin=Math.sin(yaw);
        return new Vec3(d.x*cos+d.z*sin,d.y,d.z*cos-d.x*sin);
    }

    private static double 比例(double d,double size) {
        return size>0 ? Math.clamp(2*d/size,-1,1) : 0;
    }

    private static float 朝向(Entity e,float partial) {
        return e instanceof LivingEntity body ? Mth.rotLerp(partial,body.yBodyRotO,body.yBodyRot)*Mth.DEG_TO_RAD : 0;
    }

    public static Vec3 位置(Entity e,Vec3 local,float partial) {
        var pos = 位置(e.getBoundingBox(),朝向(e,partial),local);
        return partial==1 ? pos : pos.add(e.getPosition(partial).subtract(e.position()));
    }

    static Vec3 位置(AABB box,float yaw,Vec3 local) {
        var d = 旋转(local,-yaw);
        double max = Math.max(Math.abs(d.x),Math.abs(d.z));
        double scale = max>0 ? local.horizontalDistance()/max : 0;
        return box.getCenter().add(d.x*scale*box.getXsize()*.5,d.y*box.getYsize()*.5,d.z*scale*box.getZsize()*.5);
    }
}
