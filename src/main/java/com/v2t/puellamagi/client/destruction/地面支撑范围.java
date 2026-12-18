package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.foundation.physics.着地姿态;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.List;

/** Block collision faces at the entity's foot plane, expressed in render-local coordinates. */
final class 地面支撑范围 implements 着地姿态.支撑面 {
    private final List<AABB> surfaces=new ArrayList<>();
    private final double cosine,sine;
    private final double tolerance;

    地面支撑范围(LivingEntity entity, float partial) {
        float yaw=net.minecraft.util.Mth.rotLerp(partial,entity.yBodyRotO,entity.yBodyRot);
        double angle=Math.toRadians(180-yaw);
        cosine=Math.cos(angle);
        sine=Math.sin(angle);
        double x=entity.getX(), y=entity.getY(), z=entity.getZ();
        var box=entity.getBoundingBox();
        tolerance=Math.max(1e-6,Math.ulp((float)entity.getBbHeight()));
        double r=Math.max(entity.getBbHeight(),entity.getBbWidth());
        var band=new AABB(x-r,y-tolerance,z-r,x+r,y+tolerance,z+r);
        boolean below=false;
        for (var shape:entity.level().getBlockCollisions(entity,band)) {
            for (var face:shape.toAabbs()) {
                if (Math.abs(face.maxY-y)>tolerance) continue;
                surfaces.add(face.move(-x,-y,-z));
                below|=face.maxX>box.minX && face.minX<box.maxX && face.maxZ>box.minZ && face.minZ<box.maxZ;
            }
        }
        if (!below) surfaces.clear();
    }

    boolean empty() { return surfaces.isEmpty(); }

    @Override public boolean under(float x,float z) {
        double wx=cosine*x+sine*z, wz=-sine*x+cosine*z;
        for (var b:surfaces) {
            if (wx>=b.minX-tolerance && wx<=b.maxX+tolerance && wz>=b.minZ-tolerance && wz<=b.maxZ+tolerance)
                return true;
        }
        return false;
    }
}
