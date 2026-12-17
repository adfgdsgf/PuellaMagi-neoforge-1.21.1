package com.v2t.puellamagi.client.transformation.effect;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.v2t.puellamagi.client.transformation.演出场景;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 真实三维的交织光丝。所有几何都由当前演出时刻反求，旁观、跳帧和快放使用相同轨迹。 */
public final class 蓝丝特效 implements 演出场景.特效 {
    private static final String[] DIGITS={"Index","Middle","Ring","Little"};
    private final 演出场景 scene;
    private final float time;
    private final 辉光 blue, core;
    private final 蓝花光纹 flower;

    public 蓝丝特效(演出场景 scene,float time,PoseStack stack,MultiBufferSource buffers) {
        this(scene,time,stack,buffers.getBuffer(RenderType.lightning()));
    }

    public 蓝丝特效(演出场景 scene,float time,PoseStack stack,VertexConsumer out) {
        this.scene=scene;
        this.time=time;
        blue=new 辉光(stack,out,time,0x2851fb);
        core=new 辉光(stack,out,time,0x95ecff);
        flower=new 蓝花光纹(blue,core);
    }

    private float at(String key) { return scene.effects.get(key).at(time,1); }

    @Override public void draw(演出场景.舞台 stage,Vec3 eye) {
        var pose=stage.after();
        float flash=at("veil.power");
        float flame=at("flame.power");
        float spark=at("sparkles.power");
        if (flash>0) veil(flash);
        if (flame>0) fire(flame);
        if (spark>0) motes(spark);
        var jewel=stage.before()!=null ? scene.sockets.get("source").locate(stage.before())
                : scene.sockets.get("accent").locate(pose);
        float size=at("crystal.size");
        if (jewel!=null && size>0) {
            flower.draw(jewel,time*1.2f,size*2.55f,at("crystal.bloom"));
            blue.diamond(jewel.x,jewel.y,jewel.z,size*1.45f,.43f);
            core.diamond(jewel.x,jewel.y,jewel.z,size,.71f);
        }
        float blossom=at("bloom.power");
        if (blossom>0) {
            var center=scene.effects.get("bloom.position").vec(time);
            flower.draw(center,at("bloom.angle"),at("bloom.radius"),blossom);
        }
        float boots=at("boots.power");
        if (pose!=null && boots>0) {
            float travel=at("boots.travel");
            wind(scene.sockets.get("ankleLeft").locate(pose),1,travel,boots);
            wind(scene.sockets.get("ankleRight").locate(pose),-1,travel,boots);
        }
        if (pose!=null && at("ripple.power")>0) {
            var root=scene.sockets.get("braid").locate(pose);
            if (root!=null) cascade(root,at("ripple.travel"),at("ripple.power"));
        }
        if (pose!=null && at("bow.power")>0) {
            var knot=scene.sockets.get("ribbon").locate(pose);
            if (knot!=null) {
                float power=at("bow.power");
                helix(knot.x,knot.y+.5f,knot.z,-1,2.5f,time*10,1.15f,.43f,power);
                core.diamond(knot.x-1.1f,knot.y,knot.z,.37f,power);
            }
        }
        float cuff=at("cuff.power");
        if (pose!=null && cuff>0) {
            float u=at("cuff.travel");
            float trail=at("fingertips.power");
            for(int i=0;i<DIGITS.length;i++) {
                var tip=scene.sockets.get(DIGITS[i]).locate(pose);
                if(tip==null) continue;
                float beat=Math.max(0,1-Math.abs(5*u-i*.6f-1.25f));
                core.diamond(tip.x,tip.y,tip.z,.095f+.12f*beat,trail*(.45f+.55f*beat));
            }
            cuff(pose.get(scene.sockets.get("cuffRight").joint()),scene.sockets.get("cuffRight").point(),u,cuff);
            cuff(pose.get(scene.sockets.get("cuffLeft").joint()),scene.sockets.get("cuffLeft").point(),u,cuff);
        }
        float hem=at("lace.power");
        if (hem>0) spiral(hem,at("lace.height"),at("lace.radius"));
        float tension=at("threads.power");
        if (pose!=null && tension>0) {
            var a=scene.sockets.get("left").locate(pose);
            var b=scene.sockets.get("right").locate(pose);
            if (a!=null && b!=null) weave(a,b,tension);
        }
        float wave=(time-scene.landing)/scene.life;
        if (wave>=0 && wave<1) {
            float radius=scene.radius*Mth.sqrt(wave);
            core.ring(.28f,radius,1-wave,0,0);
            blue.ring(.35f,radius*.91f,1-wave,.35f,time*4);
        }
    }

    /** 公主辫下方依次滑落的梭光，与发梢同步下行。 */
    private void cascade(Vector3f root,float travel,float power) {
        for(int i=-3;i<=3;i++) {
            float x=0,y=0,z=0;
            for(int j=0;j<=18;j++) {
                float f=j/18f;
                float u=travel*1.28f-.042f*Math.abs(i)-.42f*f;
                if(u<0) break;
                float nx=root.x+i*(.89f+.59f*u)+.44f*Mth.sin(8*u+i);
                float ny=root.y-12*u+.38f*Mth.cos(i*3);
                float nz=root.z+1.36f+u*3;
                float strength=power*(1-f)*Math.clamp(5*(1.1f-u),0,1);
                if (j==0) core.diamond(nx,ny,nz,.21f,strength);
                else {
                    蓝花光纹.line(blue,x,y,z,nx,ny,nz,.14f,strength*.54f);
                    蓝花光纹.line(core,x,y,z,nx,ny,nz,.037f,strength);
                }
                x=nx; y=ny; z=nz;
            }
        }
    }

    /** 围绕手腕局部轴绕线，袖口翻转时光线随骨骼旋转。 */
    private void cuff(org.joml.Matrix4f matrix,Vector3f wrist,float u,float strength) {
        if (matrix==null) return;
        var p=new Vector3f();
        for (int side=-1;side<=1;side+=2) {
            float x=0,y=0,z=0;
            for (int i=0;i<=56;i++) {
                float s=i/56f;
                float angle=side*(u*10-s*8);
                float radius=5.8f-1.7f*u+s*.55f;
                matrix.transformPosition(wrist.x+Mth.cos(angle)*radius,wrist.y+6-9*u+s*3,
                        wrist.z+Mth.sin(angle)*radius,p);
                float alpha=strength*(1-s);
                if (i==0) core.diamond(p.x,p.y,p.z,.19f,alpha);
                else {
                    蓝花光纹.line(blue,x,y,z,p.x,p.y,p.z,.116f,.41f*alpha);
                    蓝花光纹.line(core,x,y,z,p.x,p.y,p.z,.031f,alpha);
                }
                x=p.x; y=p.y; z=p.z;
            }
        }
    }

    private void wind(Vector3f ankle,int sign,float travel,float power) {
        if (ankle==null) return;
        float u=Math.clamp(travel*1.12f-(sign>0?.12f:0),0,1);
        float y=ankle.y-1.25f+u*11;
        helix(ankle.x,y,ankle.z-.45f,sign,1.45f+.6f*(1-u),time*9,2.2f,.28f,power);
    }

    private void spiral(float power,float height,float radius) {
        for (int sign=-1;sign<=1;sign+=2)
            helix(0,height,0,sign,radius,time*4.3f,6,1.1f,power);
    }

    /** 梭头牵出有长度的光线，尾端逐渐变细、变暗。 */
    private void helix(float cx,float y,float cz,int sign,float radius,float phase,float trail,float amp,float power) {
        float x=0,h=0,z=0;
        for(int i=0;i<=72;i++) {
            float u=i/72f;
            float a=sign*(phase-u*8.6f);
            float r=radius+u*amp;
            float nx=cx+Mth.cos(a)*r,nz=cz+Mth.sin(a)*r,ny=y-trail*u+sign*amp*Mth.sin(a*3);
            if(i==0) core.diamond(nx,ny,nz,.28f*amp+.12f,power);
            else {
                float w=power*(1-u);
                strand(blue,x,h,z,nx,ny,nz,.51f*amp*w,.6f*w);
                strand(core,x,h,z,nx,ny,nz,.073f*w,w);
            }
            x=nx; h=ny; z=nz;
        }
    }

    // 双向缠绕的魔力丝线随光心收放，留出空隙看清内部轮廓。
    private void veil(float power) {
        float span=at("veil.span");
        var center=scene.effects.get("veil.position").vec(time);
        for (int i=0;i<24;i++) {
            float sign=i%2==0?1:-1;
            float start=i*Mth.TWO_PI/24+sign*time*2;
            float lastX=0,lastZ=0;
            for (int j=0;j<=32;j++) {
                float u=j/32f,a=start+sign*u*4;
                float radius=(3+15*Mth.sin(u*Mth.PI))*span;
                float x=radius*Mth.cos(a),z=radius*Mth.sin(a);
                float y=center.y+(u-.5f)*50*span;
                if (j>0) {
                    float w=(.08f+power*power*.67f)*Mth.sin(Mth.PI*u);
                    float dx=Mth.sin(a)*w,dz=-Mth.cos(a)*w;
                    blue.vertex(lastX-dx,y-50*span/32,lastZ-dz,power*.24f);
                    blue.vertex(lastX+dx,y-50*span/32,lastZ+dz,power*.77f);
                    blue.vertex(x+dx,y,z+dz,power*.77f);
                    blue.vertex(x-dx,y,z-dz,power*.24f);
                }
                lastX=x; lastZ=z;
            }
        }
    }

    private void fire(float power) {
        for (int i=0;i<32;i++) {
            float a=i*2.4f+time*.43f;
            float h=(15+23*(.5f+.5f*Mth.sin(7*i+time*4)))*power;
            float r=7+3*Mth.sin(i*13);
            for (int j=0;j<12;j++) {
                float t=j/12f, next=(j+1)/12f;
                edge(a,h,r,t,-1,power); edge(a,h,r,t,1,power);
                edge(a,h,r,next,1,power); edge(a,h,r,next,-1,power);
            }
        }
    }

    private void edge(float a,float h,float r,float u,float side,float power) {
        float angle=a+.24f*Mth.sin(u*8+a*3-time*5)*u+side*.135f*(1-u);
        float radius=r+u*u*4;
        blue.vertex(radius*Mth.cos(angle),u*h,radius*Mth.sin(angle),power*(1-u)*.37f);
    }

    // 光丝一端固定在左手，另一端绕过躯干前方后收于右手。两层宽度给细线留出光晕。
    private void weave(Vector3f a,Vector3f b,float power) {
        float fan=at("threads.spread");
        for (int i=-3;i<=3;i++) {
            float x=a.x,y=a.y,z=a.z;
            for (int j=1;j<=36;j++) {
                float t=j/36f;
                float bow=Mth.sin(t*Mth.PI);
                float spread=bow*fan;
                float nx=Mth.lerp(t,a.x,b.x);
                float ny=Mth.lerp(t,a.y,b.y)+spread*(i*1.05f*Mth.cos(t*5+time*2)+.52f*Mth.sin(time*4+i+t*7));
                float nz=Mth.lerp(t,a.z,b.z)-bow*(2.65f+spread*Mth.cos(time*2+i));
                strand(blue,x,y,z,nx,ny,nz,.21f,power*.25f);
                strand(core,x,y,z,nx,ny,nz,.047f,power*.93f);
                x=nx; y=ny; z=nz;
            }
        }
        core.diamond(a.x,a.y,a.z,.55f,power);
        core.diamond(b.x,b.y,b.z,.55f,power);
    }

    private static void strand(辉光 light,float x,float y,float z,float nx,float ny,float nz,float w,float power) {
        light.vertex(x,y-w,z,power); light.vertex(x,y+w,z,power);
        light.vertex(nx,ny+w,nz,power); light.vertex(nx,ny-w,nz,power);
    }

    private void motes(float power) {
        for (int i=0;i<86;i++) {
            float u=(i*.618034f+time*(.24f+.07f*Mth.sin(i)))%1;
            float a=i*2.4f+time*.7f+u*.8f;
            float r=9+u*7+4*Mth.sin(i*1.3f);
            core.diamond(r*Mth.cos(a),u*42,r*Mth.sin(a),.21f+.12f*Mth.sin(i+time*5),
                    power*Mth.sin(u*Mth.PI));
        }
    }
}
