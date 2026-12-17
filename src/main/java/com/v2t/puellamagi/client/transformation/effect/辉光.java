package com.v2t.puellamagi.client.transformation.effect;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.util.Mth;

/** 以角色局部坐标绘制可叠加的发光几何。 */
public record 辉光(PoseStack stack,VertexConsumer out,float time,int color) {
    public 辉光(PoseStack stack,MultiBufferSource buffers,float time) {
        this(stack,buffers.getBuffer(RenderType.lightning()),time,0xd192ff);
    }
    void ring(float h,float r,float power,float amp,float turn) {
        for (int i=0;i<80;i++) {
            float a=i*Mth.TWO_PI/80,b=(i+1)*Mth.TWO_PI/80;
            float y=h+amp*Mth.sin(a+turn), z=h+amp*Mth.sin(b+turn);
            float width=amp==0?.65f:.3f;
            vertex(r*Mth.cos(a),y,r*Mth.sin(a),power);
            vertex(r*Mth.cos(b),z,r*Mth.sin(b),power);
            vertex((r+width)*Mth.cos(b),z+width,(r+width)*Mth.sin(b),power*.12f);
            vertex((r+width)*Mth.cos(a),y+width,(r+width)*Mth.sin(a),power*.12f);
        }
    }
    public void diamond(float x,float y,float z,float r,float power) {
        for (int i=0;i<4;i++) {
            float a=i*Mth.HALF_PI+time*3,b=a+Mth.HALF_PI;
            vertex(x,y+r*1.7f,z,power);
            vertex(x+r*Mth.cos(a),y,z+r*Mth.sin(a),power*.32f);
            vertex(x,y-r*1.7f,z,power*.8f);
            vertex(x+r*Mth.cos(b),y,z+r*Mth.sin(b),power*.55f);
        }
    }
    void vertex(float x,float y,float z,float power) {
        out.addVertex(stack.last(),x,y,z).setColor(color>>16,(color>>8)&255,color&255,(int)(Math.clamp(power,0,1)*255));
    }
}
