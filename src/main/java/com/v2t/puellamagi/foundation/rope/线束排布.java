package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/**
 * 在横向周期曲面的展开图上给线体让位。x、y 按实际距离计，z 是离开表面的距离。
 * 按共同横截面取样，与下笔方向、采样密度以及是否来自同一根线无关。
 */
public final class 线束排布 {
    private 线束排布() {}

    private record 切面(boolean 横向,int 序号) {}
    private static final class 样点 {
        final Vec3 原位;
        double 横距;
        Vec3 偏移 = Vec3.ZERO;

        样点(Vec3 point,double distance) { 原位=point; 横距=distance; }
    }

    public static List<List<Vec3>> 求解(List<List<Vec3>> paths,double period,double height,double diameter) {
        if (!(period>0 && height>0 && diameter>0)) throw new IllegalArgumentException("Invalid surface dimensions");
        int columns = Math.max(1,(int)Math.ceil(period/diameter));
        int rows = Math.max(1,(int)Math.ceil(height/diameter));
        var sections = new HashMap<切面,List<样点>>();
        var lines = new ArrayList<List<样点>>();
        for (var path : paths) {
            var samples = new ArrayList<样点>();
            lines.add(samples);
            samples.add(new 样点(path.getFirst(),Double.NaN));
            for (int i=1; i<path.size(); i++) {
                var a = path.get(i-1);
                var b = path.get(i);
                double dx = b.x-a.x;
                dx -= period*Math.floor(dx/period+.5);
                double dy = b.y-a.y;
                boolean horizontal = Math.abs(dx)>=Math.abs(dy);
                double step = horizontal ? period/columns : height/rows;
                double start = (horizontal ? a.x : a.y)/step;
                double span = (horizontal ? dx : dy)/step;
                if (Math.abs(span)<1e-10) continue;
                int direction = span>0 ? 1 : -1;
                // 半格取样，端点单独保留。每段只计入出口，不重复计入口。
                int index = direction>0 ? (int)Math.floor(start+.5) : (int)Math.ceil(start-.5)-1;
                for (;;index+=direction) {
                    double t = (index+.5-start)/span;
                    if (t>1) break;
                    double x = a.x+dx*t;
                    x -= period*Math.floor(x/period);
                    double y = a.y+dy*t;
                    var sample = new 样点(new Vec3(x,y,0),horizontal ? y : x);
                    var key = new 切面(horizontal,horizontal ? Math.floorMod(index,columns) : index);
                    sections.computeIfAbsent(key,k -> new ArrayList<>()).add(sample);
                    samples.add(sample);
                }
                samples.add(new 样点(b,Double.NaN));
            }
        }
        for (var entry : sections.entrySet()) {
            boolean horizontal = entry.getKey().横向;
            排列(entry.getValue(),horizontal,horizontal ? height : period,diameter);
        }
        var result = new ArrayList<List<Vec3>>();
        for (var line : lines) result.add(还原(line));
        return List.copyOf(result);
    }

    /** 保持原有次序，合并相互穿入的截面，整束放回原来的中心。贴身方向排满后向外叠。 */
    private static void 排列(List<样点> section,boolean horizontal,double width,double diameter) {
        if (section.size()<2) return;
        section.sort(Comparator.comparingDouble(point -> point.横距));
        // 竖向走线的横截面是圆，接缝不构成边界。把展开缝放在最大空隙内。
        if (!horizontal) 跨缝展开(section,width);
        double spacing = horizontal ? diameter : width/Math.PI*Math.asin(Math.min(1,Math.PI*diameter/width));
        int capacity = Math.max(1,(int)Math.floor(width/spacing));
        var groups = new ArrayList<束>();
        for (int i=0;i<section.size();i++) {
            var group = new 束(i,1,section.get(i).横距);
            while (!groups.isEmpty()) {
                var prev = groups.getLast();
                if (prev.中心()+prev.半宽(spacing)+spacing <= group.中心()-group.半宽(spacing)) break;
                groups.removeLast();
                group = new 束(prev.首,prev.数量+group.数量,prev.总和+group.总和);
            }
            groups.add(group);
        }
        for (var group : groups) {
            if (group.数量==1) continue;
            int slots = Math.min(capacity,group.数量);
            double low = group.中心()-(slots-1)*spacing*.5;
            if (horizontal) low = Math.clamp(low,0,Math.max(0,width-(slots-1)*spacing));
            for (int i=0;i<group.数量;i++) {
                var point = section.get(group.首+i);
                double delta = low+(i%slots)*spacing-point.横距;
                double z = (i/slots)*diameter;
                point.偏移 = horizontal ? new Vec3(0,delta,z) : new Vec3(delta,0,z);
            }
        }
    }

    private static void 跨缝展开(List<样点> points,double period) {
        int split = 0;
        double gap = points.getFirst().横距+period-points.getLast().横距;
        for (int i=1;i<points.size();i++) {
            double next = points.get(i).横距-points.get(i-1).横距;
            if (next>gap) {
                split=i;
                gap=next;
            }
        }
        for (int i=0;i<split;i++) points.get(i).横距+=period;
        java.util.Collections.rotate(points,-split);
    }

    private record 束(int 首,int 数量,double 总和) {
        double 中心() { return 总和/数量; }
        double 半宽(double diameter) { return (数量-1)*diameter*.5; }
    }

    private static List<Vec3> 还原(List<样点> line) {
        // 原稿顶点沿相邻截面的偏移连续插值，不把各段交界当作新的线头。
        int previous = -1;
        for (int i=0; i<=line.size(); i++) {
            if (i<line.size() && Double.isNaN(line.get(i).横距)) continue;
            if (previous<0 && i==line.size()) break;
            var a = line.get(previous<0 ? i : previous).偏移;
            var b = i==line.size() ? a : line.get(i).偏移;
            for (int j=previous+1; j<i; j++) line.get(j).偏移=a.lerp(b,(double)(j-previous)/(i-previous));
            previous=i;
        }
        var result = new ArrayList<Vec3>();
        for (int i=0; i<line.size(); i++) {
            var point = line.get(i);
            var shift = point.偏移;
            if (i>0 && i+1<line.size()) shift=shift.lerp(line.get(i-1).偏移.lerp(line.get(i+1).偏移,.5),.5);
            var p = point.原位.add(shift);
            if (result.isEmpty() || result.getLast().distanceToSqr(p)>1e-16) result.add(p);
        }
        return List.copyOf(result);
    }
}
