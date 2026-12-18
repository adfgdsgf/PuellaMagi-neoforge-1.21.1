package com.v2t.puellamagi.foundation.physics;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.List;

/** Reduced rigid-body model for a rendered entity. World translation remains owned by Minecraft. */
public final class 着地姿态 {
    public interface 支撑面 { boolean under(float x,float z); }
    public record 形体(List<Vector3f> vertices, Vector3f center, float inertia) {}
    private static final int SUBSTEPS=6;
    private static final Quaternionf 直立=new Quaternionf();
    private final Quaternionf rotation=new Quaternionf(), previous=new Quaternionf();
    private final Vector3f angular=new Vector3f(), center=new Vector3f();
    private final List<Vector3f> contacts=new ArrayList<>();
    private final List<Vector3f> rotated=new ArrayList<>();
    private float offset, lastOffset, speed;

    /** 支撑突然失效时，水平惯性绕接地点转化为角运动。 */
    public void 失稳(形体 body,Vector3f velocity) {
        float bottom=Float.POSITIVE_INFINITY;
        for (var v:body.vertices) bottom=Math.min(bottom,v.y);
        float height=body.center.y-bottom;
        float response=height/(body.inertia+height*height);
        angular.add(velocity.z*response,0,-velocity.x*response);
    }

    public void tick(形体 body,float gravity,支撑面 ground) {
        tick(body,gravity,ground,0);
    }

    /** 载体的主动支撑能力随接触生效。无接触不施力，无支撑则保持自由翻倒。 */
    public void tick(形体 body,float gravity,支撑面 ground,float support) {
        // Rebase the transform when another cut moves the centroid, without resetting attitude.
        var delta=new Vector3f(body.center).sub(center);
        offset+=rotation.transform(new Vector3f(delta)).y-delta.y;
        center.set(body.center);
        previous.set(rotation);
        lastOffset=offset;
        // 没有支撑面时，腾空运动交给实体自身的运动系统。
        if (ground==null || gravity<=0) return;
        float dt=1f/SUBSTEPS;
        float passive=(float)Math.pow(1-Math.clamp(support,0,1),dt);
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
                if (passive<1) {
                    rotation.slerp(直立,1-passive);
                    angular.mul(passive);
                }
                var pivot=支撑多边形.nearest(contacts);
                float impulse=gravity*dt/(body.inertia+bottom*bottom+pivot.lengthSquared());
                angular.add(-pivot.z*impulse,0,pivot.x*impulse).mul(drag);
            }
            rotation.integrate(dt,angular.x,0,angular.z).normalize();
        }
    }

    public Matrix4f matrix(float alpha) {
        var q=new Quaternionf(previous).slerp(rotation,alpha);
        return new Matrix4f().translation(center.x,center.y+lastOffset+(offset-lastOffset)*alpha,center.z)
                .rotate(q).translate(-center.x,-center.y,-center.z);
    }
}
