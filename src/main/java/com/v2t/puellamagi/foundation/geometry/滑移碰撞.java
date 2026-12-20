package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** 扫掠带半径的点。接触时消除压入表面的分量，保留面内位移。相邻查询共用局部碰撞形状。 */
public final class 滑移碰撞 {
    private static final double 容差 = 1e-5;
    /** 空间内最多有三个独立约束方向。 */
    public static final int 最大接触次数=3;
    private final 碰撞场景 世界;
    private final double 半径;
    // 仅跨同一次求解的多轮迭代保留截面，下一次读取世界时重新采集。
    private ArrayList<AABB> 形状 = new ArrayList<>();
    private record 截面格(int x,double minY,double maxY,int z) {}
    private record 局部(AABB 范围,ArrayList<AABB> 形状) {}
    private final Map<截面格,局部> 平面格;
    private AABB 邻域;
    private boolean 触地;

    public 滑移碰撞(碰撞场景 world, double radius) {
        this(world,radius,false);
    }

    /** 已由支撑面限定高度的质点只在该水平截面滑动，地板不重复参与挤出。 */
    public static 滑移碰撞 水平截面(碰撞场景 world,double radius) {
        return new 滑移碰撞(world,radius,true);
    }

    private 滑移碰撞(碰撞场景 world,double radius,boolean horizontal) {
        平面格 = horizontal ? new HashMap<>() : null;
        世界 = world;
        半径 = radius + 容差;
    }

    private boolean 仅水平() { return 平面格!=null; }
    public boolean 已触地() { return 触地; }

    private void 查询(Vec3 a, Vec3 b) {
        if (邻域 != null && 邻域.contains(a) && 邻域.contains(b)) return;
        if(仅水平()) {
            var key=new 截面格((int)Math.floor(a.x),Math.min(a.y,b.y),Math.max(a.y,b.y),(int)Math.floor(a.z));
            var cell=平面格.computeIfAbsent(key,this::截面);
            if(cell.范围.contains(b)){
                邻域=cell.范围;
                形状=cell.形状;
                return;
            }
        }
        邻域 = new AABB(a,b).inflate(1,仅水平() ? 容差 : 1,1);
        if(仅水平()) 形状=new ArrayList<>();
        else 形状.clear();
        收集(邻域,形状);
    }

    private 局部 截面(截面格 key) {
        var bounds=new AABB(key.x-1,key.minY-容差,key.z-1,key.x+2,key.maxY+容差,key.z+2);
        var boxes=new ArrayList<AABB>();
        收集(bounds,boxes);
        return new 局部(bounds,boxes);
    }

    private void 收集(AABB bounds,ArrayList<AABB> boxes) {
        double y=仅水平() ? 0 : 半径;
        世界.收集(bounds.inflate(半径,y,半径),box -> boxes.add(box.inflate(半径,y,半径)));
    }

    private record 接触(Vec3 点, Vec3 法向) {}
    private static final Direction[] 各面 = Direction.values();

    /** 朝箱内为正，朝箱外为负。 */
    private static double 深度(AABB box, Vec3 point, Direction face) {
        var axis = face.getAxis();
        return face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? box.max(axis) - point.get(axis) : point.get(axis) - box.min(axis);
    }

    /** 起点可能恰在表面，或在上一刻之后被新方块包住。找最短的可行脱离方向。 */
    private 接触 脱离(Vec3 point) {
        接触 best = null;
        double min = Double.POSITIVE_INFINITY;
        for (var box : 形状) {
            if (!box.contains(point)) continue;
            for (var face : 各面) {
                if (仅水平() && face.getAxis()==Direction.Axis.Y) continue;
                double depth = 深度(box,point,face);
                if (depth >= min) continue;
                var axis = Vec3.atLowerCornerOf(face.getNormal());
                var exit = point.add(axis.scale(depth + 容差));
                if (形状.stream().anyMatch(other -> other.contains(exit))) continue;
                min = depth;
                best = new 接触(exit,axis);
            }
        }
        return best;
    }

    /** 固定点可位于碰撞体内部，离开它之后的线段才受该碰撞体约束。 */
    public Vec3 出口(Vec3 anchor) {
        查询(anchor,anchor);
        var exit = 脱离(anchor);
        return exit == null ? anchor : exit.点;
    }

    private static final Direction.Axis[] 各轴=Direction.Axis.values();

    /** 线段与膨胀盒的进入区间。射线选取通常忽略起点，连续接触必须保留 t=0 的压入。
     * 平行贴面或朝外移动没有进入区间，不能挡住沿地表的滑动。 */
    private 接触 首碰(Vec3 a, Vec3 b) {
        查询(a,b);
        接触 best=null;
        double first=1;
        for(var box:形状) {
            if(!box.intersects(a,b)) continue;
            double enter=Double.NEGATIVE_INFINITY,leave=1;
            Direction face=null;
            for(var axis:各轴) {
                double start=a.get(axis),delta=b.get(axis)-start;
                double min=box.min(axis),max=box.max(axis);
                if(delta==0) {
                    if(start<=min || start>=max) { face=null; break; }
                    continue;
                }
                double near=((delta>0 ? min : max)-start)/delta;
                double far=((delta>0 ? max : min)-start)/delta;
                if(near>enter) {
                    enter=near;
                    face=Direction.fromAxisAndDirection(axis,delta>0 ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE);
                }
                leave=Math.min(leave,far);
                if(enter>=leave || enter>=first) break;
            }
            if(face==null || enter<0 || enter>=first || enter>=leave) continue;
            if(仅水平() && face.getAxis()==Direction.Axis.Y) continue;
            first=enter;
            var normal=Vec3.atLowerCornerOf(face.getNormal());
            best=new 接触(a.lerp(b,enter).add(normal.scale(容差)),normal);
        }
        return best;
    }

    /** 两端已在盒外时，短段本身仍可能横切一条棱。按分离轴求最短的整体退出位移。 */
    public Vec3 线段分离(Vec3 a,Vec3 b) {
        查询(a,b);
        Vec3 result=Vec3.ZERO;
        for(var box:形状) {
            if(!box.intersects(a,b) || box.clip(a,b).isEmpty()) continue;
            var edge=b.subtract(a);
            var center=a.lerp(b,.5).subtract(box.getCenter());
            Vec3 best=null;
            double min=Double.POSITIVE_INFINITY;
            for(var face:各面) {
                var axis=Vec3.atLowerCornerOf(face.getNormal());
                if(face.getAxisDirection()==Direction.AxisDirection.NEGATIVE) axis=axis.cross(edge).normalize();
                if(axis.lengthSqr()==0 || (仅水平() && axis.y!=0)) continue;
                double offset=center.dot(axis);
                double depth=接触面.投影半径(box,axis)+Math.abs(edge.dot(axis))*.5-Math.abs(offset);
                if(depth>=min) continue;
                var shift=axis.scale(Math.copySign(Math.max(0,depth)+容差,offset));
                // 相接的碰撞体没有可用的内部缝隙。例如贴地短段不能从柱底向下退出。
                if(受阻(box,a.add(shift),b.add(shift))) continue;
                min=depth;
                best=shift;
            }
            if(best!=null && best.lengthSqr()>result.lengthSqr()) result=best;
        }
        return result;
    }

    private boolean 受阻(AABB source,Vec3 a,Vec3 b) {
        for(var box:形状)
            if(box!=source && (box.contains(a) || box.contains(b) || box.clip(a,b).isPresent())) return true;
        return false;
    }

    public Vec3 滑动(Vec3 from, Vec3 to) {
        查询(from,to);
        var inside = 脱离(from);
        if (inside != null) {
            from = inside.点;
            to = 沿面(inside,to);
        }
        for (int i=0;i<最大接触次数;i++) {
            var hit = 首碰(from,to);
            if (hit == null) return to;
            from = hit.点;
            to = 沿面(hit,to);
        }
        return from;
    }

    private Vec3 沿面(接触 hit, Vec3 to) {
        var 剩余=to.subtract(hit.点);
        if (hit.法向.y>0 && 剩余.dot(hit.法向)<0) 触地=true;
        return hit.点.add(沿面分量(剩余,hit.法向));
    }

    /** 只裁掉压向接触面的位移，切向和离面位移仍能走完。 */
    public static Vec3 沿面分量(Vec3 位移,Vec3 单位外法向) {
        double 压入=位移.dot(单位外法向);
        return 压入<0 ? 位移.subtract(单位外法向.scale(压入)) : 位移;
    }

    /** 贴面连接相邻节点。压入的位移在同一面上消解，不能把整段缩成一个接触点。 */
    public Vec3 接续(Vec3 parent, Vec3 target, double span) {
        for (int i=0; i<最大接触次数; i++) {
            Vec3 next = 限长(parent,target,span);
            var hit = 首碰(parent,next);
            if (hit == null) return next;
            target = 沿面(hit,target);
        }
        return 限长(parent,target,span);
    }

    public static Vec3 限长(Vec3 parent, Vec3 point, double span) {
        if (parent.distanceToSqr(point) <= span * span) return point;
        return parent.add(point.subtract(parent).normalize().scale(span));
    }
}
