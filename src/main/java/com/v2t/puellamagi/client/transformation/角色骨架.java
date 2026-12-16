package com.v2t.puellamagi.client.transformation;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.*;

/** 将原版和 Bedrock 方块统一为 Y 向上、面朝 -Z 的骨架。模型只在加载时烘焙。 */
final class 角色骨架 {
    record 点(Vector3f pos, float u, float v, float headWeight) {
        点(Vector3f pos,float u,float v) { this(pos,u,v,0); }
        void transform(Matrix4f own,Matrix4f head,Vector3f dest,Vector3f scratch) {
            if (headWeight==0 || head==null) own.transformPosition(pos,dest);
            else if (headWeight==1) head.transformPosition(pos,dest);
            else own.transformPosition(pos,dest).lerp(head.transformPosition(pos,scratch),headWeight);
        }
    }
    record 面(点[] points, Vector3f normal) {}
    record 骨(String name, String parent, Vector3f pivot, Vector3f rest, List<面> faces) {}
    static final float STAGE = 44;
    static final float UNIT = 1.875f/STAGE;
    final List<骨> bones;
    final float height;
    final ResourceLocation texture;

    角色骨架(List<骨> bones, float height, ResourceLocation texture) {
        this.bones = 发束绑定.烘焙(bones);
        this.height = height;
        this.texture = texture;
    }

    Map<String,Matrix4f> draw(AbstractClientPlayer player, PoseStack stack, MultiBufferSource buffers, int light,
              float partial, 时轮.动作 track, float time, float cut, boolean before) {
        var out = buffers.getBuffer(RenderType.entityCutoutNoCull(texture == null ? player.getSkin().texture() : texture));
        var matrices = new HashMap<String,Matrix4f>();
        var clip = new 裁面(stack.last(), out, light, cut, before);
        float scale = STAGE / height;
        var root = new Matrix4f().scaling(scale);
        float stride = player.walkAnimation.position(partial) * .6662f;
        float speed = Math.min(1, player.walkAnimation.speed(partial));
        float swing = Mth.cos(stride) * speed * 65;
        float age = player.tickCount + partial;
        float blend = track == null ? 1 : Math.clamp(1-(track.duration()-time)/.35f,0f,1f);
        for (var bone : bones) {
            String key = bone.name;
            var matrix = new Matrix4f(matrices.getOrDefault(bone.parent,root));
            matrices.put(key,matrix);
            var rot = new Vector3f(bone.rest);
            if (track != null) {
                var offset = track.sample(key,"position",time);
                if (offset != null) matrix.translate(offset.div(scale));
                var turn = track.sample(key,"rotation",time);
                if (turn != null) rot.add(turn.mul(1-blend));
            }
            if (blend > 0) {
                switch (key) {
                    case "Head" -> {
                        rot.y += blend * Mth.wrapDegrees(Mth.rotLerp(partial,player.yHeadRotO,player.yHeadRot)
                                - Mth.rotLerp(partial,player.yBodyRotO,player.yBodyRot));
                        rot.x -= blend * player.getViewXRot(partial);
                    }
                    case "LeftArm", "RightArm" -> {
                        float side = key.equals("LeftArm") ? 1 : -1;
                        rot.x += side * swing * blend;
                        rot.z += side * (2 + 1.6f * Mth.cos(age*.09f)) * blend;
                        if (player.swinging && (side < 0) == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT))
                            rot.x += 95 * Mth.sin(player.getAttackAnim(partial)*Mth.PI) * blend;
                    }
                    case "LeftLeg" -> rot.x -= swing * blend;
                    case "RightLeg" -> rot.x += swing * blend;
                    case "UpBody" -> { if (player.isCrouching()) rot.x -= 25 * blend; }
                    case "LongHair", "Skirt" -> rot.x -= (speed*14 + Mth.sin(age*.08f)*2)*blend;
                    case "Eyelid" -> { if (track==null && age % 82 < 3) matrix.scale(0); }
                }
            }
            var p = bone.pivot;
            matrix.translate(p).rotateZYX(rot.z*Mth.DEG_TO_RAD,rot.y*Mth.DEG_TO_RAD,rot.x*Mth.DEG_TO_RAD);
            var size = track == null ? null : track.sample(key,"scale",time);
            if (size != null) matrix.scale(size);
            matrix.translate(-p.x,-p.y,-p.z);
        }
        // 同级骨骼的声明顺序不决定姿态依赖，先求完整骨架再绘制。
        clip.head=matrices.get("Head");
        for (var bone:bones) {
            var matrix=matrices.get(bone.name);
            for (var face : bone.faces) clip.emit(face,matrix);
        }
        if (track==null) {
            held(player,stack,buffers,light,matrices,true,scale);
            held(player,stack,buffers,light,matrices,false,scale);
        }
        return matrices;
    }

    private record 手臂部件(骨 bone,Matrix4f pose) {}
    private final Map<Boolean,List<手臂部件>> arms=new HashMap<>();

    boolean drawArm(boolean left,PoseStack stack,MultiBufferSource buffers,int light) {
        var parts=arms.computeIfAbsent(left,this::bakeArm);
        if (parts.isEmpty()) return false;
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        var clip=new 裁面(stack.last(),out,light,Float.POSITIVE_INFINITY,false);
        for (var part:parts)
            for (var face:part.bone.faces) clip.emit(face,part.pose);
        return true;
    }

    /** 第一人称沿用游戏提供的挥手、装备和地图变换。把肩到手的轴线对齐原版手臂局部空间。 */
    List<手臂部件> bakeArm(boolean left) {
        String side=left?"Left":"Right";
        var transforms=new HashMap<String,Matrix4f>();
        骨 shoulder=null,hand=null;
        for (var bone:bones) {
            if (bone.name.equals(side+"Arm")) shoulder=bone;
            else if (!transforms.containsKey(bone.parent)) continue;
            if (bone.name.equals(side+"HandLocator")) hand=bone;
            var m=new Matrix4f(transforms.getOrDefault(bone.parent,new Matrix4f()));
            var p=bone.pivot;
            var r=bone.rest;
            m.translate(p).rotateZYX(r.z*Mth.DEG_TO_RAD,r.y*Mth.DEG_TO_RAD,r.x*Mth.DEG_TO_RAD)
                    .translate(-p.x,-p.y,-p.z);
            transforms.put(bone.name,m);
        }
        if (shoulder==null || texture==null) return List.of();
        var anchor=shoulder.pivot;
        var axis=hand==null ? new Vector3f(0,-height*.31f,0) :
                transforms.get(hand.name).transformPosition(new Vector3f(hand.pivot)).sub(anchor);
        if (axis.lengthSquared()<1e-6f) return List.of();
        var align=new org.joml.Quaternionf().rotationTo(axis,new Vector3f(0,-1,0));
        var rotation=new Matrix4f().rotate(align).translate(-anchor.x,-anchor.y,-anchor.z);
        float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
        var q=new Vector3f();
        for (var bone:bones) {
            var pose=transforms.get(bone.name);
            if (pose==null) continue;
            pose.mulLocal(rotation);
            for (var face:bone.faces) for (var point:face.points) {
                pose.transformPosition(point.pos,q);
                min=Math.min(min,q.y); max=Math.max(max,q.y);
            }
        }
        if (!(max>min)) return List.of();
        // 原版袖长 12 像素，宽臂中心位于身体中线两侧 6 像素。
        float unit=12f/(max-min)/16;
        var placement=new Matrix4f().translation((left?6f:-6f)/16,0,0)
                .scale(unit,-unit,unit).translate(0,-max,0);
        var parts=new ArrayList<手臂部件>();
        for (var bone:bones) {
            var pose=transforms.get(bone.name);
            if (pose!=null && !bone.faces.isEmpty()) parts.add(new 手臂部件(bone,pose.mulLocal(placement)));
        }
        return List.copyOf(parts);
    }

    private void held(AbstractClientPlayer p,PoseStack stack,MultiBufferSource buffers,int light,
                      Map<String,Matrix4f> poses,boolean left,float scale) {
        boolean main=left==(p.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT);
        var item=main?p.getMainHandItem():p.getOffhandItem();
        if (item.isEmpty()) return;
        String side=left?"Left":"Right";
        String name=poses.containsKey(side+"HandLocator") ? side+"HandLocator" : side+"Arm";
        for (var bone:bones) {
            if (!name.equals(bone.name)) continue;
            var point=new Vector3f(bone.pivot);
            if (name.endsWith("Arm")) point.add(0,-height*.31f,-height*.04f);
            stack.pushPose();
            stack.mulPose(poses.get(name));
            stack.translate(point.x,point.y,point.z);
            float itemSize=1/(UNIT*scale);
            stack.scale(-itemSize,itemSize,itemSize);
            stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
            var display=left?net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                    :net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                    .renderItem(p,item,display,left,stack,buffers,light);
            stack.popPose();
            return;
        }
    }

    /** 在角色局部空间裁切，交点同时插值 UV，避免按整块切换时穿帮。 */
    private static final class 裁面 {
        final PoseStack.Pose pose;
        final VertexConsumer out;
        final int light;
        final float cut;
        final boolean above;
        Matrix4f head;
        final Vector3f scratch = new Vector3f();
        final Vector3f normal = new Vector3f();
        final Vector3f[] v = {new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
        final Vector3f[] poly = {new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
        final float[] us = new float[6], vs = new float[6];
        裁面(PoseStack.Pose pose, VertexConsumer out, int light, float cut, boolean above) {
            this.pose=pose; this.out=out; this.light=light; this.cut=cut; this.above=above;
        }
        void emit(面 face, Matrix4f matrix) {
            var points = face.points;
            int inside=0;
            for (int i=0;i<4;i++) {
                points[i].transform(matrix,head,v[i],scratch);
                if ((v[i].y > cut)==above) inside++;
            }
            if (inside==0) return;
            if (head!=null && (points[0].headWeight+points[1].headWeight+points[2].headWeight+points[3].headWeight)>0)
                normal.set(v[1]).sub(v[0]).cross(scratch.set(v[3]).sub(v[0]));
            else matrix.transformDirection(face.normal,normal);
            if (normal.lengthSquared()<1e-12f) return;
            normal.normalize();
            if (inside==4) {
                for (int i=0;i<4;i++) vertex(v[i],points[i].u,points[i].v);
                return;
            }
            int n=0;
            for (int i=0,j=3;i<4;j=i++) {
                if ((v[i].y>cut)!=(v[j].y>cut)) {
                    float f=(cut-v[j].y)/(v[i].y-v[j].y);
                    poly[n].set(v[j]).lerp(v[i],f);
                    us[n]=Mth.lerp(f,points[j].u,points[i].u);
                    vs[n++]=Mth.lerp(f,points[j].v,points[i].v);
                }
                if ((v[i].y>cut)==above) {
                    poly[n].set(v[i]); us[n]=points[i].u; vs[n++]=points[i].v;
                }
            }
            for (int i=1;i+1<n;i+=2) {
                send(0); send(i); send(i+1); send(Math.min(i+2,n-1));
            }
        }
        void send(int i) { vertex(poly[i],us[i],vs[i]); }
        void vertex(Vector3f p,float u,float v) {
            out.addVertex(pose,p).setColor(-1).setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(pose,normal.x,normal.y,normal.z);
        }
    }
}
