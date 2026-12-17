package com.v2t.puellamagi.client.transformation.effect;

import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** 以宝石为花心的双层五瓣光纹。花瓣沿中脉展开，两侧是相反卷向的弧面和描边。 */
final class 蓝花光纹 {
    private static final int PETALS=5, STEPS=22;
    private final 辉光 fill,edge;
    private final float time;

    蓝花光纹(辉光 fill,辉光 edge) {
        this.fill=fill;
        this.edge=edge;
        time=fill.time();
    }

    void draw(Vector3f center,float angle,float radius,float power) {
        if (power<=0 || radius<=0) return;
        for (int i=0;i<PETALS;i++) {
            float axis=angle+i*Mth.TWO_PI/PETALS;
            petal(center,axis,radius,power,1);
            petal(center,axis+Mth.PI/PETALS,radius*.71f,power*.84f,-1);
            float r=radius*(1.03f+.026f*Mth.sin(time*4+i));
            edge.diamond(center.x+r*Mth.sin(axis),center.y+r*Mth.cos(axis),center.z,
                    radius*.023f,power);
        }
    }

    private void petal(Vector3f center,float angle,float size,float power,int twist) {
        float dx=Mth.sin(angle),dy=Mth.cos(angle);
        for(int side=-1;side<=1;side+=2) {
            float px=center.x,py=center.y,pz=center.z,spineX=px,spineY=py,spineZ=pz;
            for (int i=1;i<=STEPS;i++) {
                float u=(float)i/STEPS;
                float wave=Mth.sin(Mth.PI*u);
                float bend=size*(.105f*twist*wave+.025f*Mth.sin(2*Mth.PI*u));
                float width=side*size*wave*(.11f+.32f*u);
                float x=center.x+dx*size*u+dy*bend,y=center.y+dy*size*u-dx*bend;
                float z=center.z+size*(.18f*wave-.09f*u*u);
                float bx=x+dy*width,by=y-dx*width,bz=z-size*wave*.135f;
                fill.vertex(spineX,spineY,spineZ,power*.03f);
                fill.vertex(px,py,pz,power*.31f);
                fill.vertex(bx,by,bz,power*.31f);
                fill.vertex(x,y,z,power*.03f);
                float glint=.41f+.35f*wave+.2f*Mth.sin(8*u-time*6+angle);
                line(edge,px,py,pz,bx,by,bz,size*.0038f,power*glint);
                line(fill,px,py,pz,bx,by,bz,size*.014f,power*.39f);
                if (side==1) line(edge,spineX,spineY,spineZ,x,y,z,size*.002f,power*.52f*wave);
                spineX=x; spineY=y; spineZ=z;
                px=bx; py=by; pz=bz;
            }
        }
    }

    /** 在花冠平面内垂直于切线挤出，竖向细丝也保有宽度。 */
    static void line(辉光 color,float x,float y,float z,float a,float b,float c,float width,float power) {
        float length=Mth.sqrt((a-x)*(a-x)+(b-y)*(b-y));
        if(length<1e-5f) return;
        float dx=(b-y)*width/length,dy=(x-a)*width/length;
        color.vertex(x-dx,y-dy,z,power); color.vertex(x+dx,y+dy,z,power);
        color.vertex(a+dx,b+dy,c,power); color.vertex(a-dx,b-dy,c,power);
    }
}
