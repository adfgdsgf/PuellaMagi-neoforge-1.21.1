package com.v2t.puellamagi.client.transformation.preview;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.v2t.puellamagi.client.transformation.model.玩家姿态;
import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.foundation.client.surface.光幕;
import com.v2t.puellamagi.foundation.client.surface.操作表面;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import com.v2t.puellamagi.foundation.geometry.预览视角;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import static java.lang.Math.*;

/** 用同一份实际预览网格绘制和取表面。落点转回模型局部坐标，转身后仍然留在原来的面上。 */
public final class 模型表面 implements 操作表面 {
    private static final int 横=70,纵=86,倍=2,宽=横*2*倍,高=纵*2*倍;
    private final float[] 深度=new float[宽*高];
    private final List<Vec3> 顶点=new ArrayList<>();
    private 角色骨架 模型;
    private Map<String,Matrix4f> 姿态;
    private Vec3 眼=Vec3.ZERO;
    private final Quaternionf 旋转=new Quaternionf();
    private long 版本;
    public long 版本() {return 版本;}
    private boolean 已投影,可取面;
    private Vec3 观察点=Vec3.ZERO;
    private final float 显示高度;

    public 模型表面(float 范围) { 显示高度=范围; }

    private void 取面(AbstractClientPlayer 人) {
        顶点.clear();
        姿态=模型.matrices(new 玩家姿态(模型.gait,0,玩家姿态.模式.idle),false,false);
        var 栈=new PoseStack();
        模型预览.居中(栈,模型,显示高度);
        var 收集=new VertexConsumer() {
            @Override public VertexConsumer addVertex(float x,float y,float z) { 顶点.add(new Vec3(x,y,z)); return this; }
            @Override public VertexConsumer setColor(int r,int g,int b,int a) {return this;}
            @Override public VertexConsumer setUv(float u,float v) {return this;}
            @Override public VertexConsumer setUv1(int u,int v) {return this;}
            @Override public VertexConsumer setUv2(int u,int v) {return this;}
            @Override public VertexConsumer setNormal(float x,float y,float z) {return this;}
        };
        模型.drawFrame(人,栈,类型->收集,LightTexture.FULL_BRIGHT,姿态,Float.POSITIVE_INFINITY,false,null);
        已投影=false;
    }

    public void 更新(AbstractClientPlayer 人,光幕 幕,Vec3 观察,预览视角 角,boolean 作图) {
        var 当前=模型预览.当前(人);
        if (当前!=模型) { 模型=当前; 取面(人); }
        观察点=幕.局部(观察);
        var 新=角.旋转();
        if(!旋转.equals(新) || 观察点.distanceToSqr(眼)>.12) 已投影=false;
        旋转.set(新);
        可取面=作图 && 观察点.z>=40;
        if(!已投影) 眼=观察点;
    }

    /** 显示人偶只需要姿态。仅在确实要贴附或拾取时才把网格投影到深度表。 */
    public boolean 准备表面() {
        if(!可取面) return false;
        if(已投影) return true;
        眼=观察点;
        Arrays.fill(深度,Float.NEGATIVE_INFINITY);
        for (int i=0;i+3<顶点.size();i+=4) {
            var a=投影(顶点.get(i));var b=投影(顶点.get(i+1));
            var c=投影(顶点.get(i+2));var d=投影(顶点.get(i+3));
            扫描(a,b,c);
            扫描(a,c,d);
        }
        已投影=true;
        版本++;
        return true;
    }

    public Vec3 转向(Vec3 p) { return new Vec3(旋转.transform(p.toVector3f())); }
    @Override public Vec3 投影(Vec3 p) {
        Vec3 v=转向(p);
        double k=眼.z/max(1,眼.z-v.z);
        return new Vec3(眼.x+(v.x-眼.x)*k,眼.y+(v.y-眼.y)*k,v.z);
    }

    private void 扫描(Vec3 a,Vec3 b,Vec3 c) {
        double dx=b.x-a.x,dy=b.y-a.y,u=c.x-a.x,v=c.y-a.y;
        double 面积=dx*v-dy*u;
        if (abs(面积)<1e-6) return;
        int 左=max(0,(int)ceil((min(a.x,min(b.x,c.x))+横)*倍));
        int 右=min(宽-1,(int)floor((max(a.x,max(b.x,c.x))+横)*倍));
        int 上=max(0,(int)ceil((min(a.y,min(b.y,c.y))+纵)*倍));
        int 下=min(高-1,(int)floor((max(a.y,max(b.y,c.y))+纵)*倍));
        for(int y=上;y<=下;y++) for(int x=左;x<=右;x++) {
            double px=x/(double)倍-横-a.x,py=y/(double)倍-纵-a.y;
            double s=(px*v-py*u)/面积,t=(py*dx-px*dy)/面积;
            if(s<0 || t<0 || s+t>1) continue;
            double z=眼.z-1/((1-s-t)/(眼.z-a.z)+s/(眼.z-b.z)+t/(眼.z-c.z));
            int i=y*宽+x;
            深度[i]=max(深度[i],(float)z);
        }
    }

    @Override public boolean 可见(Vec3 投影) {
        int x=(int)round((投影.x+横)*倍),y=(int)round((投影.y+纵)*倍);
        return x>=0 && x<宽 && y>=0 && y<高 && 准备表面() && Float.isFinite(深度[y*宽+x]) && 投影.z+1.5>=深度[y*宽+x];
    }

    /** 在指定容差内找最近的可见表面。未落到人物时明确返回空。 */
    @Override public Vec3 落点(Vec3 点,double 容差) {
        if(abs(点.x)>横+容差 || abs(点.y)>纵+容差 || !准备表面()) return null;
        int x=(int)round((点.x+横)*倍),y=(int)round((点.y+纵)*倍);
        if (x>=0 && x<宽 && y>=0 && y<高 && Float.isFinite(深度[y*宽+x])) return 反投影(y*宽+x);
        if(容差<=0) return null;
        int r=(int)ceil(容差*倍);
        int 最小=r*r+1,最近=-1;
        for(int v=max(0,y-r);v<=min(高-1,y+r);v++) for(int u=max(0,x-r);u<=min(宽-1,x+r);u++) {
            int i=v*宽+u;
            if(!Float.isFinite(深度[i])) continue;
            int d=(v-y)*(v-y)+(u-x)*(u-x);
            if(d<最小) {最近=i;最小=d;}
        }
        return 最近<0?null:反投影(最近);
    }

    private Vec3 反投影(int 最近) {
        double z=深度[最近];
        Vec3 屏=new Vec3((最近%宽)/(double)倍-横,(最近/宽)/(double)倍-纵,0);
        return new Vec3(旋转.transformInverse(屏.lerp(眼,z/眼.z).toVector3f()));
    }

    public void 绘制(RenderLevelStageEvent 事件,AbstractClientPlayer 人,光幕 幕) {
        var 栈=new PoseStack();
        栈.mulPose(幕.矩阵(事件.getPoseStack().last().pose(),事件.getCamera().getPosition()));
        栈.mulPose(旋转);
        模型预览.居中(栈,模型,显示高度);
        var 批=Minecraft.getInstance().renderBuffers().bufferSource();
        模型.drawFrame(人,栈,批,LightTexture.FULL_BRIGHT,姿态,Float.POSITIVE_INFINITY,false,null);
        批.endBatch();
    }
}
