package com.v2t.puellamagi.foundation.physics;

import com.v2t.puellamagi.foundation.geometry.接触面;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 以母体原点为基准的瞬时运动。平行扫过时各处共用入射方向，
 * 扇形扩散时按作用点取局部射线，单位弧长上的能量随传播半径减小。
 */
public record 分离运动(Vec3 平移, Vec3 角速度, Vec3 前向, Vec3 波源) {
    public Vec3 点速度(Vec3 offset) { return 平移.add(角速度.cross(offset)); }

    public Vec3 分离(盒体运动 body, AABB box, Vec3 plane, Vec3 normal, double speed) {
        Vec3 center=box.getCenter();
        // 支撑消失会解除约束，只有实际碰到切面的部分才会再受切割冲量。
        double distance=plane.subtract(center).dot(normal);
        double radius=接触面.投影半径(box,normal);
        if (Math.abs(distance)>radius+1e-6) return 点速度(center);
        Vec3 face=center.add(normal.scale(distance));
        Vec3 point=new Vec3(Math.clamp(face.x,box.minX,box.maxX),
                Math.clamp(face.y,box.minY,box.maxY), Math.clamp(face.z,box.minZ,box.maxZ));
        Vec3 tangent=前向;
        if (波源!=null) {
            Vec3 ray=point.subtract(波源);
            Vec3 radial=ray.subtract(normal.scale(ray.dot(normal)));
            if (radial.dot(前向)>0) {
                tangent=radial.normalize();
                // speed 是波源参考速度，近场以标准格长过渡至远场扩散。
                speed/=Math.sqrt(1+radial.length());
            }
        }
        // 每单位体积吸收相同的功，密度越高，分得的速度越小。
        Vec3 impulse=tangent.subtract(normal).normalize().scale(speed/Math.sqrt(body.物性().相对密度()));
        return body.施加(点速度(center),point.subtract(center),impulse);
    }
}
