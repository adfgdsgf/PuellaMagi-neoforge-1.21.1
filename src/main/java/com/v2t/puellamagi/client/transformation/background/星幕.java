package com.v2t.puellamagi.client.transformation.background;

import com.google.gson.JsonArray;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** 由镜头方向和演出时刻驱动的背景。远星、光带和近景星芒具有不同视差。 */
record 星幕(int night, int mist, int shine) implements 演出背景 {
    static 星幕 read(JsonArray palette) {
        if (palette == null || palette.size() != 3)
            throw new IllegalArgumentException("Expected three backdrop colors");
        return new 星幕(演出背景.color(palette.get(0)), 演出背景.color(palette.get(1)), 演出背景.color(palette.get(2)));
    }

    private static int mix(int a,int b,float t) {
        int f=Math.clamp((int)(t*256),0,256);
        return 0xff000000 | (((a&0xff00ff)*(256-f)+(b&0xff00ff)*f)>>>8 & 0xff00ff)
                | (((a&0xff00)*(256-f)+(b&0xff00)*f)>>>8 & 0xff00);
    }

    private int color(float x,float y,float t,float angle) {
        float r=x*x+.78f*y*y;
        float halo=1/(1+4.5f*r);
        float u=4*x-1.7f*y+angle*.52f;
        float a=Mth.sin(u+t*.32f+.36f*Mth.cos(3*y+t*.25f));
        float curtain=.5f+.5f*Mth.sin(u*3+1.8f*a+t*.45f);
        float light=(.55f+.45f*a)*(.7f+.3f*curtain);
        int base=mix(night,mist,halo*.88f+light*.25f);
        return mix(base,shine,halo*(.14f+.36f*light)+.07f*light);
    }

    @Override
    public void draw(GuiGraphics g,int width,int height,float time,float yaw,float pitch) {
        var out=g.bufferSource().getBuffer(RenderType.gui());
        var m=g.pose().last().pose();
        float angle=yaw*Mth.DEG_TO_RAD;
        float aspect=(float)width/height;
        int rows=32,cols=Math.ceilDiv(width*rows,height);
        int[] previous=new int[cols+1];
        for(int j=0;j<=rows;j++) {
            float v=(float)j/rows;
            int topLeft=0,bottomLeft=0;
            for(int i=0;i<=cols;i++) {
                float u=(float)i/cols;
                int top=previous[i],bottom=color((u-.5f)*aspect,v-.45f+pitch*.002f,time,angle);
                if(i>0 && j>0) {
                    float r=u*width,l=r-(float)width/cols,y=v*height,h=y-(float)height/rows;
                    out.addVertex(m,l,h,0).setColor(topLeft);
                    out.addVertex(m,l,y,0).setColor(bottomLeft);
                    out.addVertex(m,r,y,0).setColor(bottom);
                    out.addVertex(m,r,h,0).setColor(top);
                }
                previous[i]=bottom; topLeft=top; bottomLeft=bottom;
            }
        }
        for(int i=1;i<=174;i++) {
            float depth=.25f+.75f*frac(i*.41421356f);
            float x=frac(.618034f*i+depth*(angle*.082f+.009f*time))*width;
            float y=frac(.754878f*i-depth*(time*.016f+pitch*.002f))*height;
            float pulse=.5f+.5f*Mth.sin(i*21+time*(.9f+depth));
            float size=(.0011f+.0032f*pulse)*height*depth;
            int tint=mix(shine,0xffffff,pulse);
            star(out,m,x,y,size,size*1.4f,tint,.31f+pulse*.6f);
            if (i%9==0) {
                star(out,m,x,y,size*.65f,size*6,tint,pulse*.84f);
                star(out,m,x,y,size*3.2f,size*.60f,tint,pulse*.8f);
            }
        }
    }

    private static float frac(float v) { return v-Mth.floor(v); }

    private static void star(VertexConsumer out,Matrix4f m,float x,float y,float a,float b,int tint,float power) {
        int bright=(tint&0xffffff)|((int)(255*power)<<24);
        int edge=tint&0xffffff;
        for(int sign=-1;sign<=1;sign+=2) {
            out.addVertex(m,x,y,1).setColor(bright);
            out.addVertex(m,x+sign*a,y,1).setColor(edge);
            out.addVertex(m,x,y-sign*b,1).setColor(edge);
            out.addVertex(m,x-sign*a,y,1).setColor(edge);
        }
    }
}
