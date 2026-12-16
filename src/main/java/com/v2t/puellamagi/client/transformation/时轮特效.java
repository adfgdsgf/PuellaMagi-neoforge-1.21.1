package com.v2t.puellamagi.client.transformation;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;


final class 时轮特效 {
    private final 时轮 scene;
    private final float time;
    private final PoseStack stack;
    private final MultiBufferSource buffers;
    private VertexConsumer out;

    时轮特效(时轮 scene,float time,PoseStack stack,MultiBufferSource buffers) {
        this.scene=scene; this.time=time; this.stack=stack; this.buffers=buffers;
    }
    private float at(String key) { return scene.effects.get(key).at(time,1); }

    void draw(float height,java.util.Map<String,org.joml.Matrix4f> pose,net.minecraft.world.phys.Vec3 eye) {
        stack.pushPose();
        // 表盘置于演员背后，环绕镜头不会从表盘中穿过。
        stack.translate(0,23,0);
        stack.mulPose(Axis.YP.rotation((float)Math.atan2(-eye.x,eye.z)));
        stack.mulPose(Axis.XP.rotation((float)Math.atan2(eye.y-23*角色骨架.UNIT,eye.horizontalDistance())));
        stack.translate(0,0,13);
        dial(at("dial.radius"),at("dial.power"),at("dial.turn"));
        stack.popPose();
        stack.pushPose();
        stack.translate(0,.3,0);
        stack.mulPose(Axis.XP.rotationDegrees(-90));
        dial(at("seal.radius"),at("seal.power"),-time*.41f);
        stack.popPose();

        out=buffers.getBuffer(RenderType.lightning());
        float flash=at("accent.power");
        if (flash>0 && pose!=null && pose.containsKey(scene.joint)) {
            var socket=pose.get(scene.joint).transformPosition(new org.joml.Vector3f(scene.accent));
            diamond(socket.x,socket.y,socket.z,2.8f*flash,flash);
            for (int i=0;i<14;i++) {
                float angle=Mth.TWO_PI*i/14;
                float spread=flash*(3+i%3);
                diamond(socket.x+flash,socket.y+spread*Mth.cos(angle),socket.z+spread*Mth.sin(angle),.4f,flash);
            }
        }
        var p=scene.effects.get("crystal.position").vec(time);
        float size=at("crystal.size");
        if (size>0) diamond(p.x,p.y,p.z,size,1);
        float power=at("spiral.power");
        if (power>0) {
            // 连续的光幕盖住两副骨架比例不同产生的切口。
            for (int i=0;i<64;i++) {
                float a=i*Mth.TWO_PI/64,b=(i+1)*Mth.TWO_PI/64;
                for (int sign=-1;sign<=1;sign+=2) {
                    vertex(20*Mth.cos(a),height,20*Mth.sin(a),power*.67f);
                    vertex(20*Mth.cos(b),height,20*Mth.sin(b),power*.67f);
                    vertex(20*Mth.cos(b),height+sign*4,20*Mth.sin(b),0);
                    vertex(20*Mth.cos(a),height+sign*4,20*Mth.sin(a),0);
                }
            }
            ring(height,14,power,0,0);
            ring(height,16,power*.6f,2,at("spiral.turn"));
            ring(height,16,power*.6f,2,at("spiral.turn")+Mth.PI);
        }
        float wave=(time-scene.landing)/scene.life;
        if (wave>=0 && wave<1) ring(.42f,scene.radius*Mth.sqrt(wave),1-wave,0,0);
        float spark=at("sparkles.power");
        for (int i=0;i<58;i++) {
            float a=i*2.4f+time*.91f;
            float r=10+9*Mth.sin(i*.35f);
            float f=(i*.618f+time*.33f)%1;
            diamond(Mth.cos(a)*r,50*f,Mth.sin(a)*r,.25f+.13f*Mth.sin(i+time*5),spark*Mth.sin(f*Mth.PI));
        }
    }
    private void dial(float radius,float power,float turn) {
        if (power<=0) return;
        stack.mulPose(Axis.ZP.rotation(turn));
        var buffer=buffers.getBuffer(RenderType.eyes(变身演出.id("textures/transformation/dial.png")));
        float k=Math.min(1,1.45f*power);
        // 时盘从人物前后都可见，地面阵也可以从下方观察。
        for (int face=0;face<8;face++) {
            int i=face<4 ? face : 7-face;
            int u=i==1||i==2?1:0, v=i>=2?1:0;
            buffer.addVertex(stack.last(),(2*u-1)*radius,(2*v-1)*radius,0)
                    .setColor(k,k,k,1f).setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(stack.last(),0,0,-1);
        }
    }
    private void ring(float h,float r,float power,float amp,float turn) {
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
    private void diamond(float x,float y,float z,float r,float power) {
        for (int i=0;i<4;i++) {
            float a=i*Mth.HALF_PI+time*3,b=a+Mth.HALF_PI;
            vertex(x,y+r*1.7f,z,power);
            vertex(x+r*Mth.cos(a),y,z+r*Mth.sin(a),power*.32f);
            vertex(x,y-r*1.7f,z,power*.8f);
            vertex(x+r*Mth.cos(b),y,z+r*Mth.sin(b),power*.55f);
        }
    }
    private void vertex(float x,float y,float z,float power) {
        out.addVertex(stack.last(),x,y,z).setColor(209,146,255,(int)(Math.clamp(power,0,1)*255));
    }
}
