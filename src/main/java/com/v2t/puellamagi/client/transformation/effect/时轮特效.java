package com.v2t.puellamagi.client.transformation.effect;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.client.transformation.演出场景;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

public final class 时轮特效 implements 演出场景.特效 {
    private final 演出场景 scene;
    private final float time;
    private final PoseStack stack;
    private final MultiBufferSource buffers;

    public 时轮特效(演出场景 scene,float time,PoseStack stack,MultiBufferSource buffers) {
        this.scene=scene; this.time=time; this.stack=stack; this.buffers=buffers;
    }
    private float at(String key) { return scene.effects.get(key).at(time,1); }

    @Override public void draw(演出场景.舞台 stage,net.minecraft.world.phys.Vec3 eye) {
        float height=stage.cut();
        var pose=stage.after();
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

        var glow=new 辉光(stack,buffers,time);
        float flash=at("accent.power");
        var socket=pose==null?null:scene.sockets.get("accent").locate(pose);
        if (flash>0 && socket!=null) {
            glow.diamond(socket.x,socket.y,socket.z,2.8f*flash,flash);
            for (int i=0;i<14;i++) {
                float angle=Mth.TWO_PI*i/14;
                float spread=flash*(3+i%3);
                glow.diamond(socket.x+flash,socket.y+spread*Mth.cos(angle),socket.z+spread*Mth.sin(angle),.4f,flash);
            }
        }
        var p=scene.effects.get("crystal.position").vec(time);
        float size=at("crystal.size");
        if (size>0) glow.diamond(p.x,p.y,p.z,size,1);
        float power=at("spiral.power");
        if (power>0) {
            // 连续的光幕盖住两副骨架比例不同产生的切口。
            for (int i=0;i<64;i++) {
                float a=i*Mth.TWO_PI/64,b=(i+1)*Mth.TWO_PI/64;
                for (int sign=-1;sign<=1;sign+=2) {
                    glow.vertex(20*Mth.cos(a),height,20*Mth.sin(a),power*.67f);
                    glow.vertex(20*Mth.cos(b),height,20*Mth.sin(b),power*.67f);
                    glow.vertex(20*Mth.cos(b),height+sign*4,20*Mth.sin(b),0);
                    glow.vertex(20*Mth.cos(a),height+sign*4,20*Mth.sin(a),0);
                }
            }
            glow.ring(height,14,power,0,0);
            glow.ring(height,16,power*.6f,2,at("spiral.turn"));
            glow.ring(height,16,power*.6f,2,at("spiral.turn")+Mth.PI);
        }
        float wave=(time-scene.landing)/scene.life;
        if (wave>=0 && wave<1) glow.ring(.42f,scene.radius*Mth.sqrt(wave),1-wave,0,0);
        float spark=at("sparkles.power");
        for (int i=0;i<58;i++) {
            float a=i*2.4f+time*.91f;
            float r=10+9*Mth.sin(i*.35f);
            float f=(i*.618f+time*.33f)%1;
            glow.diamond(Mth.cos(a)*r,50*f,Mth.sin(a)*r,.25f+.13f*Mth.sin(i+time*5),spark*Mth.sin(f*Mth.PI));
        }
    }
    private void dial(float radius,float power,float turn) {
        if (power<=0) return;
        stack.mulPose(Axis.ZP.rotation(turn));
        var buffer=buffers.getBuffer(RenderType.eyes(变身演出.id("textures/"+变身演出.外观.portrait.resource("dial.png"))));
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
}
