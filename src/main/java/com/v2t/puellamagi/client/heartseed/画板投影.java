package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.weave.环绕图;
import com.v2t.puellamagi.system.heartseed.weave.环绕线组;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 人偶与俯视图投影实际排布，平面展开图保留原稿。绘制、点选、光标共用投影。 */
record 画板投影(int 左,int 右,int 顶,int 底,int 中心,int 半宽,double 朝向,double 半径,double 高度,
            boolean 展开模式,double 层高) {
    enum 视图 { 正视, 侧视, 俯视, 展开 }
    record 屏点(double x,double y,boolean 近侧) {}
    record 笔尖(double u,double h) {}
    private static final double 点选容差 = 3;
    interface 输出 {
        void 线段(int id,视图 view,boolean 正面,double ax,double ay,double bx,double by,double 里程);
    }

    int 侧心() { return 左+(右-左)/4-3; }
    int 分界() { return (左+右)/2; }
    int 圆心() { return (分界()+右)/2+2; }
    int 中高() { return (顶+底)/2; }
    int 圆径() { return Math.max(1,Math.min((右-分界())/2-8,(底-顶)/2-10)); }
    double 高度值(double y) { return Math.clamp((底-y)/(底-顶),0,1); }
    double 屏高(double h) { return 底-h*(底-顶); }

    boolean 在圆心(double x,double y) {
        return !展开模式 && Math.hypot(x-圆心(),y-中高())<=圆径()*.28;
    }

    boolean 在高度轴(double x,double y) {
        return !展开模式 && Math.abs(x-分界())<=6 && y>=顶-4 && y<=底+4;
    }

    boolean 可起笔(double dx,double dy) {
        return Math.hypot(dx,dy)>=点选容差;
    }

    视图 区域(double x,double y) {
        if (y<顶 || y>底 || 在高度轴(x,y)) return null;
        if (Math.abs(x-中心)<=半宽+点选容差) return 视图.正视;
        if (展开模式) return x>=左 && x<=右 ? 视图.展开 : null;
        if (Math.abs(x-侧心())<=半宽+点选容差) return 视图.侧视;
        double r=Math.hypot(x-圆心(),y-中高());
        return !在圆心(x,y) && r<=圆径()+8 ? 视图.俯视 : null;
    }

    double 方位(视图 view) { return 朝向+(view==视图.侧视 ? .25 : 0); }

    笔尖 落点(视图 view,double x,double y) {
        return switch (view) {
            case 展开 -> new 笔尖(Math.clamp((x-左)/(右-左),0,1)-.5,高度值(y));
            case 俯视 -> new 笔尖(朝向+Math.atan2(x-圆心(),y-中高())/Math.TAU,层高);
            case 正视,侧视 -> {
                int center=view==视图.正视 ? 中心 : 侧心();
                yield new 笔尖(方位(view)+Math.asin(Math.clamp((x-center)/半宽,-1,1))/Math.TAU,高度值(y));
            }
        };
    }

    屏点 显示(视图 view,double u,double h,double extra) {
        if (view==视图.展开) return new 屏点(左+(右-左)*(.5+环绕图.短弧(u)),屏高(h),true);
        double angle=(u-方位(view))*Math.TAU, scale=1+extra/半径;
        if (view==视图.俯视) return new 屏点(圆心()+圆径()*scale*Math.sin(angle),中高()+圆径()*scale*Math.cos(angle),
                Math.abs(h-层高)*(底-顶)<=点选容差);
        int center=view==视图.正视 ? 中心 : 侧心();
        return new 屏点(center+半宽*scale*Math.sin(angle),屏高(h),Math.cos(angle)>=0);
    }

    private void 片段(输出 out,int id,视图 view,Vec3 a,Vec3 b,double distance) {
        var from=显示(view,a.x,a.y,a.z);
        var to=显示(view,b.x,b.y,b.z);
        out.线段(id,view,from.近侧() || to.近侧(),from.x,from.y,to.x,to.y,distance);
    }

    void 投影(环绕图 draft,环绕线组 layout,输出 out) {
        double walked=0;
        for (int id=0;id<layout.各笔().size();id++) {
            var line=layout.各笔().get(id);
            var path=line.局部();
            double length=0;
            if (展开模式) {
                var points=draft.各笔().get(id).点();
                for (int i=1;i<points.size();i++) {
                    var a=points.get(i-1);
                    var b=points.get(i);
                    double u=环绕图.短弧(a.u())+.5, arc=a.到(b), len=a.距离(b,半径,高度);
                    int n=环绕图.弧段数(arc);
                    for (int k=0;k<n;k++) {
                        double t=(double)k/n, s=(double)(k+1)/n;
                        展开线(out,id,u+arc*t,屏高(a.h()+(b.h()-a.h())*t),u+arc*s,
                                屏高(a.h()+(b.h()-a.h())*s),walked+length+len*(t+s)/2);
                    }
                    length+=len;
                }
            }
            double total=0;
            for (int i=1;i<path.size();i++) total+=距离(path.get(i-1),path.get(i));
            length=0;
            for (int i=1;i<path.size();i++) {
                var a=path.get(i-1);
                var b=path.get(i);
                double step=距离(a,b);
                double d=walked+line.线长()*(length+step*.5)/Math.max(1e-9,total);
                片段(out,id,视图.正视,a,b,d);
                if (!展开模式) {
                    片段(out,id,视图.侧视,a,b,d);
                    片段(out,id,视图.俯视,a,b,d);
                }
                length+=step;
            }
            walked+=line.线长();
        }
    }

    private double 距离(Vec3 a,Vec3 b) {
        return Math.hypot(环绕图.短弧(b.x-a.x)*Math.TAU*半径,(b.y-a.y)*高度);
    }

    private void 展开线(输出 out,int id,double a,double ay,double b,double by,double distance) {
        double width=右-左;
        double ax=左+width*(a-Math.floor(a)), bx=左+width*(b-Math.floor(b));
        if (Math.floor(a)==Math.floor(b)) {
            out.线段(id,视图.展开,true,ax,ay,bx,by,distance);
            return;
        }
        double edge=Math.ceil(Math.min(a,b));
        double y=ay+(by-ay)*(edge-a)/(b-a);
        out.线段(id,视图.展开,true,ax,ay,b>a?右:左,y,distance);
        out.线段(id,视图.展开,true,b>a?左:右,y,bx,by,distance);
    }

    List<Integer> 命中(环绕图 draft,环绕线组 layout,视图 view,double mx,double my) {
        double[] distance=new double[draft.各笔().size()];
        java.util.Arrays.fill(distance,Double.POSITIVE_INFINITY);
        投影(draft,layout,(id,panel,front,ax,ay,bx,by,length) -> {
            if (panel!=view) return;
            double dx=bx-ax, dy=by-ay;
            double t=Math.clamp(((mx-ax)*dx+(my-ay)*dy)/Math.max(1e-10,dx*dx+dy*dy),0,1);
            double d=Math.hypot(mx-ax-t*dx,my-ay-t*dy);
            if (d<=点选容差) distance[id]=Math.min(distance[id],d+(front?0:点选容差));
        });
        var hits=new ArrayList<Integer>();
        for (int i=0;i<distance.length;i++) if (Double.isFinite(distance[i])) hits.add(i);
        hits.sort(Comparator.<Integer>comparingDouble(i -> distance[i]).thenComparing(Comparator.reverseOrder()));
        return hits;
    }
}
