package com.v2t.puellamagi.client.heartseed.workspace;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import static com.v2t.puellamagi.client.heartseed.workspace.空间取景.点;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力试样.部件;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力试样.单位;
import static java.lang.Math.*;

/** 绘制和拾取共用一帧的投影。半透明面由远到近，拾取从近向远，柔光不挡鼠标。 */
final class 空间画笔 {
    private static final int 边数 = 28;
    private static final double[] 横 = new double[边数+1], 纵 = new double[边数+1];
    static {
        for (int i=0; i<=边数; i++) {
            横[i] = cos(TAU*i/边数);
            纵[i] = sin(TAU*i/边数);
        }
    }
    private record 笔划(部件 件, 点 a, 点 b, 点 c, double 粗, int 色, double 亮, double 遮, double 深) {
        boolean 命中(double x,double y) {
            if (件 == null || b == null) return false;
            if (c != null) {
                double u = 侧(a,b,x,y), v = 侧(b,c,x,y), w = 侧(c,a,x,y);
                return abs(u+v+w) > 1e-5 && (u>=0 && v>=0 && w>=0 || u<=0 && v<=0 && w<=0);
            }
            double dx=b.x()-a.x(), dy=b.y()-a.y();
            double t=clamp(((x-a.x())*dx+(y-a.y())*dy) / max(1e-8,dx*dx+dy*dy),0,1);
            return hypot(x-a.x()-dx*t,y-a.y()-dy*t) <= max(6,粗);
        }

        private static double 侧(点 p,点 q,double x,double y) {
            return (q.x()-p.x())*(y-p.y()) - (q.y()-p.y())*(x-p.x());
        }
    }

    private final ArrayList<笔划> 图 = new ArrayList<>();
    private BufferBuilder 网格;
    private Matrix4f 变换;
    private float 绘制深度;
    private 部件 当前;
    private double 明度 = 1;

    void 清空() { 图.clear(); 切换(null,1); }
    void 切换(部件 件,double 亮度) { 当前=件; 明度=亮度; }
    部件 选取(double x,double y,double 遮挡距离) {
        for (int i=图.size()-1; i>=0; i--) {
            var 笔 = 图.get(i);
            if (-笔.深*单位 <= 遮挡距离 && 笔.命中(x,y)) return 笔.件;
        }
        return null;
    }

    void 面(点 a,点 b,点 c,int 色,double 亮,double 遮) {
        图.add(new 笔划(当前,a,b,c,0,色,亮*明度,遮,(a.z()+b.z()+c.z())/3));
    }
    void 线(点 a,点 b,double 粗,int 色,double 亮) {
        图.add(new 笔划(当前,a,b,null,粗,色,亮*明度,亮*.53,(a.z()+b.z())*.5));
    }
    void 衬光(点 a,double 径,double 遮) {
        图.add(new 笔划(null,a,null,null,径,0x0b0e34,.78,遮,a.z()));
    }
    void 晕(点 a,double 径,int 色,double 亮) {
        图.add(new 笔划(null,a,null,null,径,色,亮*明度,.036,a.z()));
    }
    void 星(点 p,double r,int 色,double 亮) {
        晕(p,r*2.2,色,亮*.28);
        晕(p,r*.68,色,亮*.85);
        for(int i=0; i<4; i++) {
            double x=横[7*i],y=纵[7*i];
            点 u=偏(p,x*r*.78,y*r*1.24);
            点 v=偏(p,(x-y)*r*.134,(y+x)*r*.134);
            点 w=偏(p,-y*r*.78,x*r*1.24);
            面(p,u,v,0xfaffff,亮,亮*.6);
            面(p,v,w,0xfaffff,亮,亮*.6);
        }
    }
    static 点 偏(点 p,double x,double y) { return new 点(p.x()+x,p.y()+y,p.z()+.02); }

    private void 顶点(double x,double y,int 色,double 亮,double 遮) {
        float k = (float)(clamp(亮,0,1)/255);
        float d=-绘制深度*(float)单位;
        网格.addVertex(变换,(float)(x*d/空间取景.焦距),(float)(y*d/空间取景.焦距),d).setColor((色>>16 & 255)*k,(色>>8 & 255)*k,
                (色 & 255)*k,(float)clamp(遮,0,1));
    }
    private void 着色(点 p,笔划 笔) { 绘制深度=(float)p.z(); 顶点(p.x(),p.y(),笔.色,笔.亮,笔.遮); }
    private void 透明(点 p,double u,double v) {
        绘制深度=(float)p.z();
        顶点(p.x()+u,p.y()+v,0,0,0);
    }

    private void 提交(笔划 画) {
        点 a=画.a,b=画.b;
        if (b == null) {
            for (int i=0;i<边数;i++) {
                着色(a,画);
                顶点(a.x()+横[i]*画.粗,a.y()+纵[i]*画.粗,0,0,0);
                顶点(a.x()+横[i+1]*画.粗,a.y()+纵[i+1]*画.粗,0,0,0);
            }
        } else if(画.c != null) {
            着色(a,画); 着色(b,画); 着色(画.c,画);
        } else {
            double dx=b.x()-a.x(),dy=b.y()-a.y();
            double l=max(1e-6,hypot(dx,dy));
            double u=-dy*画.粗/l,v=dx*画.粗/l;
            for(int s=-1;s<=1;s+=2) {
                着色(a,画); 着色(b,画); 透明(a,u*s,v*s);
                着色(b,画); 透明(b,u*s,v*s); 透明(a,u*s,v*s);
            }
        }
    }

    void 绘制(RenderLevelStageEvent event,空间取景 视) {
        提交图面(event,视,true);
    }

    void 提交图面(RenderLevelStageEvent event,空间取景 视,boolean 按深度排序) {
        图.removeIf(b -> b.a.z()>-18 || b.b!=null && b.b.z()>-18 || b.c!=null && b.c.z()>-18);
        if (图.isEmpty()) return;
        if (按深度排序) 图.sort(Comparator.comparingDouble(笔划::深));
        var 轴=new Matrix4f();
        for(int i=0;i<3;i++) {
            var v=i==0?视.右():i==1?视.下():视.前();
            轴.setColumn(i,new org.joml.Vector4f((float)v.x,(float)v.y,(float)v.z,0));
        }
        变换 = new Matrix4f(event.getPoseStack().last().pose()).mul(轴);
        网格 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (var 笔 : 图) 提交(笔);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        try {
            即时网格.绘制(网格);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            网格=null;
            变换=null;
        }
    }
}
