package com.v2t.puellamagi.development.support;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Horizontal contact patch in center-of-mass coordinates. No assumptions about the number of feet. */
final class SupportPolygon {
    private static final Comparator<Vector3f> ORDER = Comparator.comparingDouble((Vector3f p) -> p.x)
            .thenComparingDouble(p -> p.z);

    private static float cross(Vector3f a, Vector3f b, Vector3f c) {
        return (b.x-a.x)*(c.z-a.z) - (b.z-a.z)*(c.x-a.x);
    }

    private static void append(List<Vector3f> hull, int base, Vector3f p) {
        while (hull.size() >= base+2 && cross(hull.get(hull.size()-2),hull.getLast(),p)<=0)
            hull.removeLast();
        hull.add(p);
    }

    static Vector3f nearest(List<Vector3f> contacts) {
        contacts.sort(ORDER);
        List<Vector3f> hull = new ArrayList<>();
        for (var p : contacts) append(hull,0,p);
        int n = hull.size();
        for (int i=contacts.size()-2;i>=0;i--) append(hull,n-1,contacts.get(i));
        if (hull.size()>1) hull.removeLast();
        Vector3f origin = new Vector3f();
        boolean inside = hull.size()>=3;
        float best = Float.POSITIVE_INFINITY;
        Vector3f pivot = new Vector3f();
        for (int i=0;i<hull.size();i++) {
            var a=hull.get(i);
            var b=hull.get((i+1)%hull.size());
            if (cross(a,b,origin)<0) inside=false;
            float dx=b.x-a.x, dz=b.z-a.z;
            float length=dx*dx+dz*dz;
            float t=length==0 ? 0 : Math.clamp(-(a.x*dx+a.z*dz)/length,0f,1f);
            float x=a.x+t*dx, z=a.z+t*dz;
            if (x*x+z*z<best) {
                best=x*x+z*z;
                pivot.set(x,0,z);
            }
        }
        return inside ? origin : pivot;
    }
}
