package com.v2t.puellamagi.development.support;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.List;

/** Reduced rigid-body model for a rendered entity. World translation remains owned by Minecraft. */
final class GroundPose {
    interface Floor { boolean under(float x,float z); }
    record Shape(List<Vector3f> vertices, Vector3f center, float inertia) {}
    private static final int SUBSTEPS=6;
    private final Quaternionf rotation=new Quaternionf(), previous=new Quaternionf();
    private final Vector3f angular=new Vector3f(), center=new Vector3f();
    private final List<Vector3f> contacts=new ArrayList<>();
    private final List<Vector3f> rotated=new ArrayList<>();
    private float offset, lastOffset, speed;

    void tick(Shape body,float gravity,Floor ground) {
        // Rebase the transform when another cut moves the centroid, without resetting attitude.
        var delta=new Vector3f(body.center).sub(center);
        offset+=rotation.transform(new Vector3f(delta)).y-delta.y;
        center.set(body.center);
        previous.set(rotation);
        lastOffset=offset;
        if (ground==null || gravity<=0) return;
        float dt=1f/SUBSTEPS;
        float skin=gravity*dt*dt;
        float radius=(float)Math.sqrt(body.inertia);
        float drag=(float)Math.exp(-dt*Math.sqrt(gravity/radius));
        while (rotated.size()<body.vertices.size()) rotated.add(new Vector3f());
        for (int sub=0;sub<SUBSTEPS;sub++) {
            float bottom=Float.POSITIVE_INFINITY;
            for(int i=0;i<body.vertices.size();i++) {
                var v=rotated.get(i).set(body.vertices.get(i)).sub(center).rotate(rotation);
                if (ground.under(v.x+center.x,v.z+center.z)) bottom=Math.min(bottom,v.y);
                else v.y=Float.POSITIVE_INFINITY;
            }
            if (!Float.isFinite(bottom)) return;
            float floor=-bottom-center.y;
            speed-=gravity*dt;
            offset+=speed*dt;
            if (offset<=floor+skin) {
                offset=floor;
                speed=0;
                contacts.clear();
                for(int i=0;i<body.vertices.size();i++) {
                    var v=rotated.get(i);
                    if (v.y<=bottom+skin) contacts.add(v);
                }
                var pivot=SupportPolygon.nearest(contacts);
                float impulse=gravity*dt/(body.inertia+bottom*bottom+pivot.lengthSquared());
                angular.add(-pivot.z*impulse,0,pivot.x*impulse).mul(drag);
            }
            rotation.integrate(dt,angular.x,0,angular.z).normalize();
        }
    }

    Matrix4f matrix(float alpha) {
        var q=new Quaternionf(previous).slerp(rotation,alpha);
        return new Matrix4f().translation(center.x,center.y+lastOffset+(offset-lastOffset)*alpha,center.z)
                .rotate(q).translate(-center.x,-center.y,-center.z);
    }
}
