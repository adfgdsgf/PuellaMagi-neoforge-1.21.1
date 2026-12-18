package com.v2t.puellamagi.client.heartseed;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import static java.lang.Math.*;

/** 所有光路共用一张原画和一次提交。横向按弧长取样，纵向随切线转动。 */
final class 星图连缎 implements AutoCloseable {
    private static final ResourceLocation 金缎 = 资源工具.GUI纹理("heart_seed/astral_thread");
    private static final int 分段 = 36;
    private final double[] 横 = new double[分段+1], 纵 = new double[分段+1], 长 = new double[分段+1];
    private final Matrix4f 变换;
    private final BufferBuilder 网格;
    private final int 中线;

    星图连缎(GuiGraphics g,int 中线) {
        g.flush();
        this.中线 = 中线;
        变换 = g.pose().last().pose();
        网格 = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    void 铺(int a,int b,int x,int y,boolean 选, double 相) {
        铺设(a,b,x,y,选,相,0);
    }

    // 未搭上时只牵出原图的一缕细丝。固定纹样的世界宽度，避免拖动时整条纹样被压扁拉长。
    void 牵出(int a,int b,int x,int y,boolean 反接,double 相) {
        铺设(a,b,x,y,false,相,反接 ? -1 : 1);
    }

    private void 铺设(int a,int b,int x,int y,boolean 选,double 相,int 游端) {
        double 跨度 = hypot(x-a,y-b);
        if (跨度 < 1) return;
        double 弯 = min(64,跨度*.45);
        double 绕 = x<a && abs(y-b)<35 ? (b<中线 ? 1 : -1)*min(34,跨度) : 0;
        for (int i=0; i<=分段; i++) {
            double t = i/(double)分段, s = 1-t;
            横[i] = a+(x-a)*t*t*(3-2*t)+3*s*t*(s-t)*弯;
            纵[i] = b+(y-b)*t*t*(3-2*t)+sin(PI*t)*绕;
            if (i>0) 长[i] = 长[i-1]+hypot(横[i]-横[i-1],纵[i]-纵[i-1]);
        }
        double 总长 = 长[分段];
        double 取宽 = min(1,总长/126);
        double 半宽 = min(7.6,总长*.27)*(选 ? 1.12 : 1);
        for (int i=0; i<=分段; i++) {
            int 前=max(0,i-1), 后=min(分段,i+1);
            double dx=横[后]-横[前], dy=纵[后]-纵[前], t=长[i]/总长;
            double 波 = 相<0 ? 0 : exp(-pow((t-相)*13,2));
            double 比 = 半宽*(1+.12*波)/max(.001,hypot(dx,dy));
            float u = (float)(.5+(t-.5)*取宽);
            int 亮度 = 选 ? 255 : 相<0 ? 96 : (int)(235+20*波);
            int 色 = 亮度<<24 | (相<0 && !选 ? 0xcabbe9 : 0xffffff);
            if (游端!=0) {
                double 余=游端>0 ? 1-t : t;
                double 呼吸=.5+.5*cos((余+相)*2*PI);
                比*=.24+.4*sqrt(余);
                u=(float)(.065 + .055*min(1,余*总长/110));
                色=(int)((110+110*sqrt(余)+30*呼吸)*min(1,总长/9))<<24 | 0xe9eeff;
            }
            float ax=(float)(横[i]+dy*比), ay=(float)(纵[i]-dx*比);
            float bx=(float)(横[i]-dy*比), by=(float)(纵[i]+dx*比);
            if (i>0) {
                顶点(bx,by,u,.60f,色);
                顶点(ax,ay,u,.40f,色);
            }
            if (i<分段) {
                顶点(ax,ay,u,.40f,色);
                顶点(bx,by,u,.60f,色);
            }
        }
        if (相 >= 0 && 游端==0) {
            int i = 1;
            while (i<分段 && 长[i]<总长*相) i++;
            double t = (总长*相-长[i-1])/max(.001,长[i]-长[i-1]);
            float cx = (float)(横[i-1]+t*(横[i]-横[i-1]));
            float cy = (float)(纵[i-1]+t*(纵[i]-纵[i-1]));
            float 半径 = (float)(min(3,总长*.15)*sin(PI*相));
            int 色 = 0xffefffff;
            顶点(cx-半径,cy-半径,91f/2172,330f/724,色);
            顶点(cx-半径,cy+半径,91f/2172,390f/724,色);
            顶点(cx+半径,cy+半径,151f/2172,390f/724,色);
            顶点(cx+半径,cy-半径,151f/2172,330f/724,色);
        }
    }

    static void 端星(GuiGraphics g,int x,int y,boolean 选) {
        int r = 选 ? 7 : 5;
        RenderSystem.enableBlend();
        g.blit(金缎,x-r,y-r,r*2,r*2,91f,330f,60,60,2172,724);
        RenderSystem.disableBlend();
    }

    private void 顶点(float x,float y,float u,float v,int 色) {
        网格.addVertex(变换,x,y,0).setUv(u,v).setColor(色);
    }

    @Override public void close() {
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0,金缎);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            即时网格.绘制(网格);
        } finally {
            RenderSystem.disableBlend();
        }
    }
}
