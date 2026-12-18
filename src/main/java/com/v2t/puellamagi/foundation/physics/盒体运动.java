package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * 盒体内部用单位质量的惯量和冲量。位置取质心，速度以格/刻计，角速度以弧度/刻计。
 * 以转动后各轴的投影求方块接触，用接触点相对速度求冲量。
 * 采用三条主轴惯量的均值，因此自由飞行时角速度不依赖姿态。
 */
public final class 盒体运动 {
    private static final double EPS = 1e-7;
    private static final int MAX_STEPS = 32;
    private final Vec3 half;
    private final double inertia;
    private final 质量属性 mass;
    private final Quaternionf rotation = new Quaternionf();
    private final Vec3[] corners = new Vec3[8];
    private Vec3 extent;
    private Vec3 angular = Vec3.ZERO;

    public record 结果(Vec3 中心, Vec3 速度, boolean 着地) {}
    private record 接触(Vec3 normal, double depth, AABB obstacle) {}
    private static final Vec3[] AXES = {new Vec3(1,0,0), new Vec3(0,1,0), new Vec3(0,0,1)};

    public 盒体运动(Vec3 size) { this(size,Vec3.ZERO); }

    public 盒体运动(Vec3 size, Vec3 spin) {
        this(size,spin,质量属性.盒(size.x,size.y,size.z));
    }

    public 盒体运动(Vec3 size, Vec3 spin, 质量属性 mass) {
        this.mass = mass;
        angular = spin;
        if (!(size.x > 0 && size.y > 0 && size.z > 0 && Double.isFinite(size.lengthSqr())))
            throw new IllegalArgumentException("Invalid box dimensions");
        half = size.scale(.5);
        inertia = size.lengthSqr() / 18;
        投影();
    }

    public Quaternionf 朝向() { return new Quaternionf(rotation); }
    public Vec3 角速度() { return angular; }
    public double 半径() { return half.length(); }
    public AABB 包围盒(Vec3 center) { return new AABB(center.subtract(extent), center.add(extent)); }

    public static Vec3 旋转半径(Vec3 half,Quaternionf rotation) {
        return 投影(half,rotation,null);
    }

    private void 投影() { extent=投影(half,rotation,corners); }

    private static Vec3 投影(Vec3 half,Quaternionf rotation,Vec3[] corners) {
        var v = new Vector3f();
        double x=0, y=0, z=0;
        for (int i=0; i<8; i++) {
            v.set((float)((i&1)==0 ? half.x : -half.x), (float)((i&2)==0 ? half.y : -half.y),
                    (float)((i&4)==0 ? half.z : -half.z)).rotate(rotation);
            if (corners!=null) corners[i] = new Vec3(v);
            x=Math.max(x,Math.abs(v.x));
            y=Math.max(y,Math.abs(v.y));
            z=Math.max(z,Math.abs(v.z));
        }
        return new Vec3(x,y,z);
    }

    /** 在给定偏心距传入有限动能，平移和自旋分享同一份能量。 */
    public Vec3 施加(Vec3 velocity, Vec3 lever, Vec3 impulse) {
        double speed = impulse.length();
        if (speed < EPS) return velocity;
        Vec3 axis = impulse.scale(1/speed);
        return 冲量(velocity, lever, axis.scale(speed / Math.sqrt(逆有效质量(lever,axis))));
    }

    private double 逆有效质量(Vec3 lever, Vec3 axis) {
        return 1 + lever.cross(axis).lengthSqr()/inertia;
    }

    private Vec3 冲量(Vec3 v, Vec3 r, Vec3 j) {
        angular = angular.add(r.cross(j).scale(1/inertia));
        return v.add(j);
    }

    private 接触 接触面(Vec3 c, List<AABB> terrain) {
        var box = 包围盒(c);
        接触 best = null;
        for (var block : terrain) {
            if (!box.intersects(block)) continue;
            Vec3 delta = c.subtract(block.getCenter());
            Vec3 sum = extent.add(block.getXsize()*.5,block.getYsize()*.5,block.getZsize()*.5);
            Vec3 normal = null;
            double depth = Double.POSITIVE_INFINITY;
            for (var axis : AXES) {
                double gap = delta.dot(axis);
                double overlap = sum.dot(axis) - Math.abs(gap);
                if (overlap < depth) {
                    depth = overlap;
                    normal = gap < 0 ? axis.reverse() : axis;
                }
            }
            if (best != null && Math.abs(depth-best.depth)<EPS && best.normal.equals(normal))
                best = new 接触(normal,depth,best.obstacle.minmax(block));
            else if (best == null || depth > best.depth) best = new 接触(normal,depth,block);
        }
        return best;
    }

    private Vec3 碰撞(Vec3 c, Vec3 v, 接触 hit, double skin, double threshold,
                     double restitution, ToDoubleFunction<Vec3> slip) {
        var n = hit.normal;
        double bottom = -Math.abs(extent.dot(n));
        // 同时触地的点先共同承担冲击，再解各点剩余的滑动与转动。共面方块共享支撑范围。
        var a = hit.obstacle;
        Vec3 mean = Vec3.ZERO;
        int count = 0;
        for (var vertex : corners) {
            if (vertex.dot(n)<=bottom+skin) {
                mean = mean.add(vertex);
                count++;
            }
        }
        mean = mean.scale(1.0/count);
        for (int pass=0; pass<3; pass++) {
            for (int i=-1; i<corners.length; i++) {
                Vec3 corner = i<0 ? mean : corners[pass%2==0 ? i : corners.length-1-i];
                if (corner.dot(n) > bottom+skin) continue;
                Vec3 point = new Vec3(Math.clamp(c.x+corner.x,a.minX,a.maxX),
                        Math.clamp(c.y+corner.y,a.minY,a.maxY),Math.clamp(c.z+corner.z,a.minZ,a.maxZ));
                Vec3 r = point.subtract(c);
                double incident = -v.add(angular.cross(r)).dot(n);
                if (incident < EPS) continue;
                double bounce = pass==0 && i<0 && incident>threshold ? restitution : 0;
                double j = (1+bounce)*incident/逆有效质量(r,n);
                v = 冲量(v,r,n.scale(j));
                Vec3 relative = v.add(angular.cross(r));
                Vec3 tangent = relative.subtract(n.scale(relative.dot(n)));
                double speed = tangent.length();
                if (speed < EPS) continue;
                Vec3 t = tangent.scale(1/speed);
                double budget = 地面支撑.摩擦预算(j,slip.applyAsDouble(point.subtract(n.scale(EPS))));
                v = 冲量(v,r,t.scale(-Math.min(budget,speed/逆有效质量(r,t))));
            }
        }
        return v;
    }

    public record 校正(Vec3 位移, Vec3 速度) {}
    public record 双体响应(校正 本体, 校正 对方) {}

    public 质量属性 物性() { return mass; }

    /** 两块按各自质量在重叠面中心交换冲量。几何去穿透单独处理，不能转化成额外的速度。 */
    public 双体响应 互碰(Vec3 center, Vec3 v, 盒体运动 other, Vec3 otherCenter, Vec3 u,
                        弹性碰撞 material, double gravity) {
        AABB box=包围盒(center), second=other.包围盒(otherCenter);
        var hit=接触面(center,List.of(second));
        if (hit==null || hit.depth<=EPS) return null;
        Vec3 n=hit.normal, point=box.intersect(second).getCenter();
        Vec3 r=point.subtract(center), s=point.subtract(otherCenter);
        double a=mass.逆质量(), b=other.mass.逆质量();
        Vec3 relative=v.add(angular.cross(r)).subtract(u.add(other.angular.cross(s)));
        double impact=-relative.dot(n);
        if (impact>0) {
            double e=impact>gravity*2 ? material.轻载恢复系数() : 0;
            double inverse=a*逆有效质量(r,n)+b*other.逆有效质量(s,n);
            Vec3 impulse=n.scale((1+e)*impact/inverse);
            v=冲量(v,r,impulse.scale(a));
            u=other.冲量(u,s,impulse.scale(-b));
        }
        Vec3 shift=n.scale(hit.depth/(a+b));
        return new 双体响应(new 校正(shift.scale(a),v),new 校正(shift.scale(-b),u));
    }

    public 结果 推进(Vec3 c, Vec3 v, double gravity, 弹性碰撞 material,
                   List<AABB> terrain, ToDoubleFunction<Vec3> slip) {
        double travel = v.length()+gravity+angular.length()*半径();
        int count = Math.clamp((int)Math.ceil(travel/Math.min(.125, Math.min(half.x,Math.min(half.y,half.z)))),4,MAX_STEPS);
        double dt=1.0/count, skin=Math.max(EPS,gravity*dt*dt);
        boolean ground=false;
        for (int step=0; step<count; step++) {
            v=v.add(0,-gravity*dt,0);
            c=c.add(v.scale(dt));
            if (angular.lengthSqr()>EPS*EPS) {
                rotation.integrate((float)dt,(float)angular.x,(float)angular.y,(float)angular.z).normalize();
                投影();
            }
            ground=false;
            for (int axis=0;axis<3;axis++) {
                var hit=接触面(c,terrain);
                if (hit==null || hit.depth<EPS) break;
                ground |= hit.normal.y>0;
                c=c.add(hit.normal.scale(hit.depth));
                v=碰撞(c,v,hit,skin,gravity*2,material.轻载恢复系数(),slip);
            }
        }
        // 接触解算的亚步误差以内才休眠。地面撤掉或再有外力时下一刻继续求解。
        if (ground && v.length()+angular.length()*半径() < gravity*dt*.5) {
            v=Vec3.ZERO;
            angular=Vec3.ZERO;
        }
        return new 结果(c,v,ground);
    }
}
