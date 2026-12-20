package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.geometry.三角面;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 均匀柔索的重力静平衡。支点间的有效跨度决定拉伸，静长多出的部分只改变材料所在的位置。 */
public final class 悬链线 {
    private 悬链线() {}
    private static final double 容差 = 1e-6;

    /** 返回两端之间的材料路径。无余量时沿用原支点，不采样地形。 */
    public static List<Vec3> 展开(Vec3 start, Vec3 end, List<Vec3> supports, double length,
                                  double radius, 碰撞场景 world) {
        return 展开(start,end,supports,length,radius,world,垂度.帧.平衡,1);
    }

    public static List<Vec3> 展开(Vec3 start, Vec3 end, List<Vec3> supports, double length,
                                  double radius, 碰撞场景 world, 垂度.帧 fall, double partial) {
        return 求解(start,end,supports,length,radius,world,fall,partial).内点();
    }

    /** 经过位置按材料顺序记录，松开后不再依赖与绷紧时转角坐标相等。 */
    public record 走线(List<Vec3> 内点,List<Integer> 经过,List<Integer> 铺向) {}

    public static 走线 求解(Vec3 start, Vec3 end,List<Vec3> supports,double length,double radius,
                          碰撞场景 world,垂度.帧 fall,double partial) {
        return 求解(start,end,supports,length,radius,world,fall,partial,List.of());
    }

    /** 每个受地面支撑的跨段沿用先前的展开方向。收尽余量才释放这份历史。 */
    public static 走线 求解(Vec3 start, Vec3 end,List<Vec3> supports,double length,double radius,
                          碰撞场景 world,垂度.帧 fall,double partial,List<Integer> history) {
        double span = 绕线路径.长度(start,end,supports);
        length = fall.展开长度(span,length,partial);
        if (length <= span + 容差 || span < 容差) return new 走线(supports,List.of(),List.of());
        var result = new ArrayList<Vec3>();
        var turns = new ArrayList<Integer>();
        var sides = new ArrayList<Integer>();
        // 将绕行路线沿水平里程展开。侧棱挡住横移，但不提供向上的支撑力。
        var route = new ArrayList<Vec3>(supports.size()+2);
        route.add(start);
        route.addAll(supports);
        route.add(end);
        double[] floors=new double[route.size()];
        int first=0;
        for (int i=1;i<route.size()-1;i++) {
            var p=route.get(i);
            var l=route.get(i-1);
            var r=route.get(i+1);
            var below=p.add(0,-length,0);
            var ground=world.首个(p,below);
            floors[i]=ground.isEmpty() ? below.y : Math.min(p.y,ground.get().maxY+radius);
            var bottom=new Vec3(p.x,floors[i],p.z);
            // 跨过顶面、托在棱上或沿竖直段换层时，保留原来的受力点。
            if (l.subtract(p).horizontalDistance()>容差 && r.subtract(p).horizontalDistance()>容差
                    && !world.遮挡(new 三角面(l,p,bottom))
                    && !world.遮挡(new 三角面(r,p,bottom))) continue;
            sides.add(铺跨(result,turns,route,floors,first,i,length/span,radius,world,历史(history,sides.size())));
            result.add(p);
            turns.add(result.size());
            first=i;
        }
        sides.add(铺跨(result,turns,route,floors,first,route.size()-1,length/span,radius,world,历史(history,sides.size())));
        return new 走线(result,turns,List.copyOf(sides));
    }

    private static int 历史(List<Integer> sides,int index) {
        return index<sides.size() ? sides.get(index) : 0;
    }

    private static int 铺跨(List<Vec3> out,List<Integer> turns,List<Vec3> route,double[] floors,int first,int last,double ratio,
                            double radius,碰撞场景 world,int side) {
        var a=route.get(first);
        var b=route.get(last);
        double width=0,span=0;
        for (int i=first+1;i<=last;i++) {
            var edge=route.get(i).subtract(route.get(i-1));
            width+=edge.horizontalDistance();
            span+=edge.length();
        }
        double length=span*ratio;
        if (width < 容差) {
            var bottom = a.lerp(b,.5).add(0,-length*.5,0);
            var floor = world.首个(a.y < b.y ? a : b, bottom);
            if (floor.isPresent()) bottom = bottom.with(net.minecraft.core.Direction.Axis.Y,
                    Math.min(Math.min(a.y,b.y),floor.get().maxY+radius));
            out.add(bottom);
            return 0;
        }
        // 水平展开会抹掉绕行中的起伏。只把超过真实路径的余量放进悬链方程，
        // 再把相对展开弦的下沉量映回原路径，余量趋零时必须连续回到原支点。
        double height=b.y-a.y;
        double arc=Math.hypot(width,height)+(length-span);
        var curve = 曲线.求解(width,height,arc);
        double x=0,from=0;
        var left=a;
        var bed = new 贴地余长(a);
        for (int i=first+1;i<=last;i++) {
            var p=route.get(i);
            x+=p.subtract(route.get(i-1)).horizontalDistance();
            double to=i==last ? arc : Math.clamp(curve.里程(x),from,arc);
            double freeY=i==last ? b.y : p.y-curve.下沉(to);
            var right=i==last ? b : new Vec3(p.x,Math.max(freeY,floors[i]),p.z);
            采样(bed,left,right,curve,from,to,route.get(i-1).y,p.y,radius,world);
            bed.添加(right,freeY);
            if (i<last) turns.add(out.size()+bed.末点());
            left=right;
            from=to;
        }
        return bed.铺入(out,turns,length,radius,world,side);
    }

    /** 水平张力与单位重力之比、两端高差和弧长共同确定悬链线。 */
    private record 曲线(double 尺度,double 原点,double 偏移,double 基准,double 斜率) {
        static 曲线 求解(double width,double height,double length) {
            double ratio=Math.sqrt((length-height)*(length+height))/width;
            double lo=0, hi=1;
            while (Math.sinh(hi)<hi*ratio) hi*=2;
            for (int i=0;i<32;i++) {
                double mid=(lo+hi)*.5;
                if (Math.sinh(mid)<mid*ratio) lo=mid;
                else hi=mid;
            }
            double scale=width/(lo+hi);
            double origin=(height/Math.tanh((lo+hi)*.5)-length)*.5;
            return new 曲线(scale,origin,反双曲正弦(origin/scale),Math.hypot(scale,origin),height/width);
        }
        double 里程(double x) { return 尺度*Math.sinh(偏移+x/尺度)-原点; }
        double 水平(double arc) { return 尺度*(反双曲正弦((原点+arc)/尺度)-偏移); }
        double 下沉(double arc) { return Math.max(0,水平(arc)*斜率+基准-Math.hypot(尺度,原点+arc)); }
    }

    private static void 采样(贴地余长 bed,Vec3 a,Vec3 b,曲线 curve,double from,double to,
                           double startY,double endY,double radius,碰撞场景 world) {
        var delta=b.subtract(a);
        double width=delta.horizontalDistance();
        double length=to-from;
        double turn=Math.clamp(-curve.原点-from,0,length);
        double step=Math.clamp(2*radius,线形.采样间距/4,线形.采样间距);
        int before=(int)Math.ceil(turn/step);
        int after=(int)Math.ceil((length-turn)/step);
        int count=Math.max(2,before+after);
        var nodes=new Vec3[count+1];
        nodes[0]=a;
        nodes[count]=b;
        double low=Math.min(a.y,b.y);
        double leftX=curve.水平(from);
        for (int i=1;i<count;i++) {
            double arc=from+(before==0 || after==0 ? length*i/count
                    : i<=before ? turn*i/before : turn+(length-turn)*(i-before)/after);
            double t=Math.clamp((curve.水平(arc)-leftX)/width,0,1);
            double y=startY+(endY-startY)*t-curve.下沉(arc);
            nodes[i]=new Vec3(a.x+delta.x*t,y,a.z+delta.z*t);
            low=Math.min(low,y);
        }
        var free=nodes.clone();
        int strips=Math.max(1,(int)Math.ceil(width/4));
        for (int i=0;i<strips;i++) {
            var left=a.lerp(b,(double)i/strips);
            var right=a.lerp(b,(double)(i+1)/strips);
            var area=new AABB(left.x,low,left.z,right.x,Math.max(left.y,right.y),right.z).inflate(radius);
            world.收集(area,box -> 支撑(nodes,box,radius));
        }
        for (int i=1;i<count;i++) bed.添加(nodes[i],free[i].y);
    }
    private static double 反双曲正弦(double x) {
        return Math.copySign(Math.log(Math.abs(x)+Math.hypot(1,x)),x);
    }

    private static void 支撑(Vec3[] nodes, AABB box, double radius) {
        var a=nodes[0];
        var b=nodes[nodes.length-1];
        double top=box.maxY+radius;
        if (top > Math.max(a.y,b.y)+radius) return;
        var bounds = box.inflate(radius);
        double width = b.subtract(a).horizontalDistance();
        for (int i=1; i<nodes.length; i++) {
            var left=nodes[i-1];
            var right=nodes[i];
            if (Math.min(left.y,right.y)>=top) continue;
            if (Math.max(left.x,right.x)<bounds.minX || Math.min(left.x,right.x)>bounds.maxX
                    || Math.max(left.z,right.z)<bounds.minZ || Math.min(left.z,right.z)>bounds.maxZ) continue;
            left=new Vec3(left.x,box.maxY,left.z);
            right=new Vec3(right.x,box.maxY,right.z);
            if (!bounds.contains(left) && !bounds.contains(right) && bounds.clip(left,right).isEmpty()) continue;
            // 跨过顶面边沿时必须同时约束线段两端。只抬高落在盒内的点会让斜弦切穿棱角。
            double h0=a.y+(b.y-a.y)*left.subtract(a).horizontalDistance()/width;
            double h1=a.y+(b.y-a.y)*right.subtract(a).horizontalDistance()/width;
            if (Math.max(h0,h1)<box.minY) continue;
            boolean edge=Math.min(h0,h1)<top;
            for (int j=i-1;j<=i;j++) {
                if (j==0 || j==nodes.length-1) continue;
                var p=nodes[j];
                double bound=edge ? (j==i ? h1 : h0) : top;
                if (bound>p.y) nodes[j]=new Vec3(p.x,bound,p.z);
            }
        }
    }
}