package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;

/** 两根端点独立运动的线段。参数始终指向同一个材料点，可用于分摊接触反力。 */
public final class 线段扫掠 {
    private 线段扫掠() {}
    private static final double 精度=1e-8;
    public record 接触(double 甲,double 乙,Vec3 法向) {}

    /** 以最近点间的分离平面估算最早可能相碰的时间，避免两帧位置都在直径之外却换了侧。 */
    public static 接触 首次(Vec3 a,Vec3 b,Vec3 c,Vec3 d,Vec3 p,Vec3 q,Vec3 r,Vec3 s,double distance) {
        var da=p.subtract(a);
        var db=q.subtract(b);
        var dc=r.subtract(c);
        var dd=s.subtract(d);
        double time=0;
        for(int k=0;k<16;k++) {
            var x=a.add(da.scale(time));
            var y=b.add(db.scale(time));
            var z=c.add(dc.scale(time));
            var w=d.add(dd.scale(time));
            var u=y.subtract(x);
            var v=w.subtract(z);
            var h=x.subtract(z);
            double uu=u.lengthSqr(),vv=v.lengthSqr(),uv=u.dot(v),uh=u.dot(h),vh=v.dot(h);
            double det=uu*vv-uv*uv;
            double i=0,j=0;
            if (uu>精度*精度) {
                if(det>uu*vv*1e-12) i=Math.clamp((uv*vh-vv*uh)/det,0,1);
                else {
                    // 平行投影重叠时取重叠区中点，避免任意选中某个端点。
                    double lo=-uh/uu,hi=(uv-uh)/uu;
                    i=Math.clamp((Math.max(0,Math.min(lo,hi))+Math.min(1,Math.max(lo,hi)))*.5,0,1);
                }
            }
            if(vv>精度*精度) j=Math.clamp((vh+uv*i)/vv,0,1);
            if(uu>精度*精度) i=Math.clamp((uv*j-uh)/uu,0,1);
            var gap=h.add(u.scale(i)).subtract(v.scale(j));
            double length=gap.length();
            if(length<=精度) {
                var normal=u.cross(v);
                if(normal.lengthSqr()<精度*精度) {
                    var axis=uu>vv ? u : v;
                    normal=axis.cross(Math.abs(axis.y)>.9*axis.length()?new Vec3(1,0,0):new Vec3(0,1,0));
                }
                if(normal.lengthSqr()<精度*精度) return null;
                return new 接触(i,j,normal.scale(1/normal.length()));
            }
            var normal=gap.scale(1/length);
            if(length<=distance+精度) return new 接触(i,j,normal);
            double closing=Math.max(dc.dot(normal),dd.dot(normal))-Math.min(da.dot(normal),db.dot(normal));
            if(closing<=0 || length-distance>closing*(1-time)) return null;
            time+=(length-distance)/closing;
        }
        return null;
    }
}
