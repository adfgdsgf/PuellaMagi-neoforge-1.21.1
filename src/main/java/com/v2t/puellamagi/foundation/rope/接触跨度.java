package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/**
 * 将连续贴合区归为一股。沿该股的切线向两端投影，遇到折返时结束传力跨度。
 * 这是短时撞击的局部近似，整条线的静态拉伸仍由张力求解。
 */
record 接触跨度(int 股数,double 合计,List<Double> 接触里程) {
    private record 触点(int 边,double 距离平方,double 里程) {
        触点 较近(触点 other) { return 距离平方 <= other.距离平方 ? this : other; }
    }

    static 接触跨度 测量(List<Vec3> path,Vec3 center,double radius) {
        double limit = Math.pow(radius+1e-7,2);
        boolean closed = path.getFirst().distanceToSqr(path.getLast()) < 1e-12;
        boolean seam = closed && path.getFirst().distanceToSqr(center) <= limit;
        var hits = new ArrayList<触点>();
        double walked=0;
        for (int i=0;i+1<path.size();i++) {
            var a=path.get(i);
            var v=path.get(i+1).subtract(a);
            double start=walked;
            double length=v.length();
            walked+=length;
            if (length<1e-8) continue;
            double t=Math.clamp(center.subtract(a).dot(v)/v.lengthSqr(),0,1);
            double d=a.add(v.scale(t)).distanceToSqr(center);
            if (d>limit) continue;
            var point=new 触点(i,d,start+length*t);
            if (!hits.isEmpty() && a.distanceToSqr(center)<=limit)
                point=hits.removeLast().较近(point);
            hits.add(point);
        }
        // 首尾空间上接触不代表材料已经焊接。承力时合并接缝，切断时仍要处理两个端头。
        var mileage=hits.stream().map(触点::里程).toList();
        if (seam && hits.size()>1) hits.set(0,hits.getFirst().较近(hits.removeLast()));
        double total=0;
        for (var hit : hits) {
            var edge=path.get(hit.边+1).subtract(path.get(hit.边));
            var tangent=edge.normalize();
            total+=edge.length()+延伸(path,hit.边,tangent,-1,closed)+延伸(path,hit.边,tangent,1,closed);
        }
        return new 接触跨度(hits.size(),total,mileage);
    }

    private static double 延伸(List<Vec3> path,int edge,Vec3 tangent,int direction,boolean closed) {
        double length=0;
        int count=path.size()-1;
        for (int step=1;step<count;step++) {
            int i=edge+direction*step;
            if (!closed && (i<0 || i>=count)) break;
            i=Math.floorMod(i,count);
            var v=path.get(i+1).subtract(path.get(i));
            if (v.lengthSqr()<1e-16) continue;
            double projected=v.dot(tangent);
            if (projected<=1e-10) break;
            length+=projected;
        }
        return length;
    }
}
