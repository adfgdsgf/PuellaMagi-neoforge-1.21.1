package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.weave.环绕图;
import com.v2t.puellamagi.system.heartseed.weave.环绕线组;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 人偶与俯视图投影实际排布，平面展开图保留原稿。绘制、点选、光标共用投影。 */
record 画板投影(int 左,int 右,int 顶,int 底,int 中心,int 半宽,周向画带 画带,double 半径,double 高度,
            模式 布局,double 层高,double 俯仰) {
    画板投影(int 左,int 右,int 顶,int 底,int 中心,int 半宽,周向画带 画带,double 半径,double 高度,模式 布局,double 层高) {
        this(左,右,顶,底,中心,半宽,画带,半径,高度,布局,层高,0);
    }

    enum 视图 { 正视, 环面, 俯视, 展开 }
    enum 模式 {
        单人(视图.正视,视图.俯视), 环视(视图.环面,视图.俯视), 展开(视图.正视,视图.展开);
        final List<视图> 面板;
        模式(视图 main,视图 aux) { 面板=List.of(main,aux); }
        视图 主视图() { return 面板.getFirst(); }
    }

    /** 以每秒圈数表示转速。笔尖进入外侧区域后平滑加速，回到中央立即停下。 */
    double 转速(视图 panel,double x) {
        if (panel==视图.环面) return 画带.转速(x);
        if (panel!=视图.正视) return 0;
        double at=(x-中心)/半宽;
        double t=Math.clamp((Math.abs(at)-.66)/.34,0,1);
        return Math.copySign(.42*t*t*(3-2*t),at);
    }

    record 屏点(double x,double y,boolean 近侧) {}
    record 笔尖(double u,double h) {}
    private static final double 点选容差 = 3;
    interface 输出 {
        void 线段(int id,视图 view,boolean 正面,double ax,double ay,double bx,double by,double 里程);
    }

    int 分界() { return 布局==模式.单人 ? 左+(右-左)/4 : 画带.右()+10; }
    int 画区左() { return 布局==模式.环视 ? 画带.左() : 中心-半宽; }
    int 画区右() { return 布局==模式.环视 ? 画带.右() : 中心+半宽; }
    int 圆心() { return (分界()+右)/2+2; }
    int 中高() { return (顶+底)/2; }
    int 圆径() { return Math.max(1,Math.min((右-分界())/2-8,(底-顶)/2-10)); }
    double 高度值(double y) { return Math.clamp((底-y)/(底-顶),0,1); }
    double 屏高(double h) { return 底-h*(底-顶); }

    boolean 在圆心(double x,double y) {
        return 布局!=模式.展开 && Math.hypot(x-圆心(),y-中高())<=圆径()*.28;
    }

    boolean 在高度轴(double x,double y) {
        return 布局!=模式.展开 && Math.abs(x-分界())<=6 && y>=顶-4 && y<=底+4;
    }

    boolean 可起笔(double dx,double dy) {
        return Math.hypot(dx,dy)>=点选容差;
    }

    视图 区域(double x,double y) {
        if (y<顶 || y>底 || 在高度轴(x,y)) return null;
        if (x>=画区左()-点选容差 && x<=画区右()+点选容差) return 布局.主视图();
        if (布局==模式.展开) return x>=左 && x<=右 ? 视图.展开 : null;
        double r=Math.hypot(x-圆心(),y-中高());
        return !在圆心(x,y) && r<=圆径()+8 ? 视图.俯视 : null;
    }

    屏点 光标(视图 from,视图 panel,double x,double y) {
        var at=落点(from,x,y);
        // 两个外沿表示同一方位，光标保留在玩家实际触及的这一边。
        if (from==panel && panel==视图.环面)
            return new 屏点(Math.clamp(x,画带.左(),画带.右()),纵坐标(panel,at.u,at.h,0),true);
        if (from==panel && panel==视图.展开)
            return new 屏点(Math.clamp(x,左,右),屏高(at.h),true);
        return 显示(panel,at.u,at.h,0);
    }

    /** 正交圆柱的前半面。环视中每一段使用该段的正面，展开图、俯视图仍是原始坐标。 */
    private double 面角(视图 面,double u) {
        double 正面=面==视图.环面?Math.rint(u*周向画带.面数)/周向画带.面数:画带.朝向();
        return (u-正面)*Math.TAU;
    }
    double 纵比() {
        double a=Math.toRadians(俯仰);
        return 1/Math.max(1,Math.cos(a)+2*半径/高度*Math.abs(Math.sin(a)));
    }
    private double 纵偏(视图 面,double u,double extra) {
        return (半径+extra)/高度*Math.cos(面角(面,u))*Math.sin(Math.toRadians(俯仰));
    }
    private double 纵坐标(视图 面,double u,double h,double extra) {
        double v=(.5-h)*Math.cos(Math.toRadians(俯仰))+纵偏(面,u,extra);
        return 屏高(.5-v*纵比());
    }
    private 笔尖 还原(视图 面,double u,double y) {
        double v=((y-顶)/(底-顶)-.5)/纵比();
        return new 笔尖(u,Math.clamp(.5-(v-纵偏(面,u,0))/Math.cos(Math.toRadians(俯仰)),0,1));
    }

    笔尖 落点(视图 view,double x,double y) {
        return switch (view) {
            case 展开 -> new 笔尖(Math.clamp((x-左)/(右-左),0,1)-.5,高度值(y));
            case 俯视 -> new 笔尖(画带.朝向()+Math.atan2(x-圆心(),y-中高())/Math.TAU,层高);
            case 正视 -> 还原(view,画带.朝向()+Math.asin(Math.clamp((x-中心)/半宽,-1,1))/Math.TAU,y);
            case 环面 -> 还原(view,画带.周向(x),y);
        };
    }

    屏点 显示(视图 view,double u,double h,double extra) {
        if (view==视图.展开) return new 屏点(左+(右-左)*(.5+环绕图.短弧(u)),屏高(h),true);
        if (view==视图.环面) return new 屏点(画带.横坐标(u),纵坐标(view,u,h,extra),true);
        double angle=(u-画带.朝向())*Math.TAU, scale=1+extra/半径;
        if (view==视图.俯视) return new 屏点(圆心()+圆径()*scale*Math.sin(angle),中高()+圆径()*scale*Math.cos(angle),
                Math.abs(h-层高)*(底-顶)<=点选容差);
        return new 屏点(中心+半宽*scale*Math.sin(angle),纵坐标(view,u,h,extra),Math.cos(angle)>=0);
    }

    private void 片段(输出 out,int id,视图 view,Vec3 a,Vec3 b,double distance) {
        var from=显示(view,a.x,a.y,a.z);
        var to=显示(view,b.x,b.y,b.z);
        if (view==视图.环面 || view==视图.展开) {
            int left=view==视图.环面 ? 画带.左() : 左;
            int right=view==视图.环面 ? 画带.右() : 右;
            int period=view==视图.环面 ? 画带.周宽() : right-left;
            double dx=环绕图.短弧((to.x-from.x)/period)*period;
            // 在窗口边缘裁开跨缝的线，画面两头的短段仍属于同一笔。
            double min=Math.min(from.x,from.x+dx), max=Math.max(from.x,from.x+dx);
            int first=(int)Math.ceil((left-max)/period), last=(int)Math.floor((right-min)/period);
            for (int i=first;i<=last;i++) {
                double ax=from.x+i*period, bx=ax+dx;
                double x0=Math.clamp(ax,left,right), x1=Math.clamp(bx,left,right);
                double slope=Math.abs(dx)<1e-9 ? 0 : (to.y-from.y)/dx;
                out.线段(id,view,true,x0,from.y+(x0-ax)*slope,x1,to.y+(x1-bx)*slope,distance);
            }
            return;
        }
        out.线段(id,view,from.近侧() || to.近侧(),from.x,from.y,to.x,to.y,distance);
    }

    void 投影(环绕图 draft,环绕线组 layout,输出 out) {
        double walked=0;
        for (int id=0;id<layout.各笔().size();id++) {
            var line=layout.各笔().get(id);
            var path=line.局部();
            double length=0;
            if (布局==模式.展开) {
                var points=draft.各笔().get(id).点();
                for (int i=1;i<points.size();i++) {
                    var a=points.get(i-1);
                    var b=points.get(i);
                    double len=a.距离(b,半径,高度);
                    int n=环绕图.弧段数(a.到(b));
                    var start=new Vec3(a.u(),a.h(),0);
                    var end=new Vec3(a.u()+a.到(b),b.h(),0);
                    for (int k=0;k<n;k++) {
                        double t=(double)k/n, s=(double)(k+1)/n;
                        片段(out,id,视图.展开,start.lerp(end,t),start.lerp(end,s),walked+length+len*(t+s)/2);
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
                片段(out,id,布局.主视图(),a,b,d);
                if (布局!=模式.展开) 片段(out,id,视图.俯视,a,b,d);
                length+=step;
            }
            walked+=line.线长();
        }
    }

    private double 距离(Vec3 a,Vec3 b) {
        return Math.hypot(环绕图.短弧(b.x-a.x)*Math.TAU*半径,(b.y-a.y)*高度);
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
