package com.v2t.puellamagi.client.transformation.model;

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
public final class 角色骨架 {
    record 点(Vector3f pos, float u, float v, float weight) {
        点(Vector3f pos,float u,float v) { this(pos,u,v,0); }
        void transform(Matrix4f own,Matrix4f anchor,Vector3f dest,Vector3f scratch) {
            if (weight==0 || anchor==null) own.transformPosition(pos,dest);
            else if (weight==1) anchor.transformPosition(pos,dest);
            else own.transformPosition(pos,dest).lerp(anchor.transformPosition(pos,scratch),weight);
        }
    }
    record 面(点[] points, Vector3f normal, int cube) {
        面(点[] points,Vector3f normal) { this(points,normal,0); }
    }
    record 绑定(String target,float low,float high) {
        float 权重(float y) {
            float t=Math.clamp((y-low)/(high-low),0f,1f);
            return t*t*(3-2*t);
        }
    }
    record 握姿(boolean left,Vector3f rotation) {}
    record 骨(String name, String parent, Vector3f pivot, Vector3f rest, List<面> faces,握姿 grip,衣料约束 cloth) {
        骨(String name,String parent,Vector3f pivot,Vector3f rest,List<面> faces) {
            this(name,parent,pivot,rest,faces,null,null);
        }
    }
    public static final float STAGE = 44;
    public static final float UNIT = 1.875f/STAGE;
    final List<骨> bones;
    private final Map<String, 骨> byName;
    final float height;
    public final float stageHeight;

    float scale() { return stageHeight / height; }
    final Map<String,绑定> anchors;
    private final 变身伤口 伤口 = new 变身伤口();
    public final 玩家姿态.步态 gait;
    public final ResourceLocation texture;

    角色骨架(List<骨> bones, float height, ResourceLocation texture) {
        this(bones,height,texture,Map.of(),null,STAGE);
    }

    角色骨架(List<骨> bones,float height,ResourceLocation texture,Map<String,绑定> anchors,玩家姿态.步态 gait,float stageHeight) {
        this.stageHeight = stageHeight;
        this.anchors=Map.copyOf(anchors);
        this.gait=gait;
        this.bones = List.copyOf(bones);
        this.byName = bones.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(骨::name, b -> b));
        if (gait != null && gait.suspension() != null) {
            var style = gait.suspension();
            if (!byName.containsKey("Head") || !byName.containsKey(style.anchor()) || !byName.keySet().containsAll(style.gesture().tracks().keySet()))
                throw new IllegalArgumentException("Unbound item gesture");
        }
        this.height = height;
        this.texture = texture;
    }

    public Map<String,Matrix4f> draw(AbstractClientPlayer player, PoseStack stack, MultiBufferSource buffers, int light,
              float partial, 骨骼动作.动作 track, float time, float cut, boolean before) {
        return drawPose(player,stack,buffers,light,new 玩家姿态(player,partial,track,time,gait),cut,before,track==null);
    }

    public Map<String,Matrix4f> drawPose(AbstractClientPlayer player,PoseStack stack,MultiBufferSource buffers,int light,
                                  玩家姿态 pose,float cut,boolean before,boolean equipment) {
        return drawPose(player,stack,buffers,light,pose,cut,before,equipment,null);
    }

    public Map<String,Matrix4f> drawPose(AbstractClientPlayer player,PoseStack stack,MultiBufferSource buffers,int light,
                                  玩家姿态 pose,float cut,boolean before,boolean equipment,随身光层 光层) {
        var matrices=matrices(pose,equipment && !item(player,true).isEmpty(),equipment && !item(player,false).isEmpty());
        // 只在世界里的常态角色上应用伤口。演出、解除过渡和预览始终使用完整原稿。
        var mesh=equipment && cut==Float.POSITIVE_INFINITY && !before
                ? 伤口.读取(this,player,matrices) : Map.<String,List<面>>of();
        drawFrame(player,stack,buffers,light,matrices,cut,before,null,mesh);
        if (光层!=null && cut==Float.POSITIVE_INFINITY && !before) {
            var 消费=光层.顶点(buffers,texture==null?player.getSkin().texture():texture);
            var 层=new 裁面(stack.last(),消费,light,cut,before,false);
            层.坐标比例=4096f/height;
            层.时间=光层.相位();
            层.底色=光层.底色值();
            for(var bone:bones) {
                if(bone.faces.isEmpty()) continue;
                int 色=光层.色值(bone.name);
                if(色==0) {
                    for(var 父=byName.get(bone.parent);父!=null && 色==0;父=byName.get(父.parent)) 色=光层.色值(父.name);
                }
                if(色<=0) continue;
                层.显色=色;
                提交骨骼(层,bone,matrices,mesh);
            }
        }
        if (equipment) {
            if (player.hasData(com.v2t.puellamagi.core.registry.模组附件.丝线显现)) {
                缠丝(player, stack, buffers, matrices, true);
                缠丝(player, stack, buffers, matrices, false);
            }
            held(player,stack,buffers,light,matrices,true,pose);
            held(player,stack,buffers,light,matrices,false,pose);
        }
        return matrices;
    }

    public void drawFrame(AbstractClientPlayer player,PoseStack stack,MultiBufferSource buffers,int light,
                   Map<String,Matrix4f> matrices,float cut,boolean before,Map<String,织装过渡.蒙皮> shape) {
        drawFrame(player,stack,buffers,light,matrices,cut,before,shape,Map.of());
    }

    private void drawFrame(AbstractClientPlayer player,PoseStack stack,MultiBufferSource buffers,int light,
                   Map<String,Matrix4f> matrices,float cut,boolean before,Map<String,织装过渡.蒙皮> shape,
                   Map<String,List<面>> mesh) {
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(texture==null?player.getSkin().texture():texture));
        emit(stack,out,light,matrices,cut,before,shape,false,mesh);
        if (shape!=null) {
            var glow=buffers.getBuffer(RenderType.entityTranslucentEmissive(
                    ResourceLocation.withDefaultNamespace("textures/misc/white.png"),false));
            emit(stack,glow,light,matrices,cut,before,shape,true,mesh);
        }
    }

    void emit(PoseStack stack,VertexConsumer out,int light,Map<String,Matrix4f> matrices,float cut,boolean before,
              Map<String,织装过渡.蒙皮> shape,boolean glowing,Map<String,List<面>> mesh) {
        var clip = new 裁面(stack.last(),out,light,cut,before,glowing);
        for (var bone:bones) {
            clip.skin=shape==null?null:shape.get(bone.name);
            if (clip.skin!=null && !clip.skin.visible() || glowing && clip.skin==null) continue;
            提交骨骼(clip,bone,matrices,mesh);
        }
    }

    private void 提交骨骼(裁面 clip,骨 bone,Map<String,Matrix4f> matrices,Map<String,List<面>> mesh) {
        var matrix=matrices.get(bone.name);
        clip.cloth=bone.cloth==null?null:bone.cloth.solve(matrix,matrices,scale());
        var binding=anchors.get(bone.name);
        clip.anchor=binding==null?null:matrices.get(binding.target);
        for (var face : mesh.getOrDefault(bone.name,bone.faces)) {
            var panels=clip.skin==null?null:clip.skin.panels(face);
            if (panels==null) clip.emit(face,matrix);
            else for(var panel:panels) clip.emit(panel,matrix);
        }
    }

    public Vector3f 关节位置(Map<String,Matrix4f> 姿态,String 名) {
        var 骨=byName.get(名);
        return 骨==null?null:姿态.get(名).transformPosition(new Vector3f(骨.pivot));
    }

    public Map<String,Matrix4f> matrices(玩家姿态 pose,boolean leftHeld,boolean rightHeld) {
        var matrices = new HashMap<String,Matrix4f>();
        float scale = scale();
        var root = new Matrix4f().scaling(scale);
        boolean physicalGrip = gait == null || gait.suspension() == null;
        for (var bone : bones) {
            String key = bone.name;
            var matrix = new Matrix4f(matrices.getOrDefault(bone.parent,root));
            matrices.put(key,matrix);
            var grip=bone.grip();
            boolean holding=physicalGrip && grip!=null && (grip.left()?leftHeld:rightHeld);
            pose.apply(bone,matrix,scale,holding);
        }
        return matrices;
    }

    private record 手臂部件(骨 bone,Matrix4f pose) {}
    private final Map<Boolean,List<手臂部件>> arms=new HashMap<>();

    public boolean drawArm(boolean left,PoseStack stack,MultiBufferSource buffers,int light) {
        return drawArm(left,stack,buffers,light,null);
    }

    public boolean drawArm(boolean left,PoseStack stack,MultiBufferSource buffers,int light,随身光层 光层) {
        var parts=arms.computeIfAbsent(left,this::bakeArm);
        if (parts.isEmpty()) return false;
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        var clip=new 裁面(stack.last(),out,light,Float.POSITIVE_INFINITY,false,false);
        for (var part:parts)
            for (var face:part.bone.faces) clip.emit(face,part.pose);
        if(光层!=null && 光层.色值(left?"LeftArm":"RightArm")>0) {
            var 层=new 裁面(stack.last(),光层.顶点(buffers,texture),light,Float.POSITIVE_INFINITY,false,false);
            层.时间=光层.相位();
            层.底色=光层.底色值();
            层.显色=光层.色值(left?"LeftArm":"RightArm");
            层.坐标比例=4096f/height;
            for(var part:parts) for(var face:part.bone.faces) 层.emit(face,part.pose);
        }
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

    private static net.minecraft.world.item.ItemStack item(AbstractClientPlayer p,boolean left) {
        boolean main=left==(p.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT);
        return main?p.getMainHandItem():p.getOffhandItem();
    }

    private void 缠丝(AbstractClientPlayer player, PoseStack stack, MultiBufferSource buffers,
                    Map<String, Matrix4f> poses, boolean left) {
        String side = left ? "Left" : "Right";
        var palm = byName.get(side + "HandLocator");
        if (palm == null) return;
        var elbow = palm;
        while (elbow != null && !elbow.name.equalsIgnoreCase(side + "Forearm"))
            elbow = byName.get(elbow.parent);
        if (elbow != null) com.v2t.puellamagi.client.heartseed.前臂缠丝.骨架(player, left, stack, buffers,
                poses.get(elbow.name).transformPosition(new Vector3f(elbow.pivot)),
                poses.get(palm.name).transformPosition(new Vector3f(palm.pivot)));
    }

    private void held(AbstractClientPlayer p,PoseStack stack,MultiBufferSource buffers,int light,
                      Map<String,Matrix4f> poses,boolean left,玩家姿态 pose) {
        var item=item(p,left);
        if (item.isEmpty()) return;
        String side = left ? "Left" : "Right";
        String name = poses.containsKey(side + "HandLocator") ? side + "HandLocator" : side + "Arm";
        var bone = byName.get(name);
        if (bone == null) return;
        var point = new Vector3f(bone.pivot);
        if (name.endsWith("Arm")) point.add(0, -height * .31f, -height * .04f);
        var matrix = poses.get(name);
        if (pose.control(left) != null) {
            var style = gait.suspension();
            var origin = poses.get(style.anchor()).transformPosition(new Vector3f(byName.get(style.anchor()).pivot));
            var palm = matrix.transformPosition(point);
            var mouth = poses.get("Head").transformPosition(new Vector3f(style.mouth()));
            悬物渲染.world(p, item, style, pose.control(left), origin, palm, mouth, stack, buffers, light);
            return;
        }
        stack.pushPose();
        try {
            stack.mulPose(matrix);
            stack.translate(point.x, point.y, point.z);
            float itemSize = 1 / (UNIT * scale());
            stack.scale(-itemSize, itemSize, itemSize);
            stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
            var display = left ? net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                    : net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                    .renderItem(p, item, display, left, stack, buffers, light);
        } finally {
            stack.popPose();
        }
    }

    /** 在角色局部空间裁切，交点同时插值 UV，避免按整块切换时穿帮。 */
    private static final class 裁面 {
        final PoseStack.Pose pose;
        final VertexConsumer out;
        final int light;
        final float cut;
        final boolean above;
        Matrix4f anchor;
        衣料约束.形变 cloth;
        final Vector3f scratch = new Vector3f();
        final Vector3f normal = new Vector3f();
        final Vector3f[] v = {new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
        final Vector3f[] poly = {new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
        final float[] us = new float[6], vs = new float[6];
        int 显色,时间,底色;
        float 坐标比例;
        final boolean glowing;
        final int[] tint=new int[4];
        织装过渡.蒙皮 skin;
        裁面(PoseStack.Pose pose, VertexConsumer out, int light, float cut, boolean above,boolean glowing) {
            this.glowing=glowing;
            this.pose=pose; this.out=out; this.light=light; this.cut=cut; this.above=above;
        }
        void emit(面 face, Matrix4f matrix) {
            var points = face.points;
            int inside=0;
            for (int i=0;i<4;i++) {
                points[i].transform(matrix,anchor,v[i],scratch);
                if (cloth!=null) cloth.apply(v[i],matrix,scratch);
                if (skin!=null) tint[i]=skin.deform(points[i].pos,v[i],scratch);
                if ((v[i].y > cut)==above) inside++;
            }
            if (inside==0) return;
            if (cloth!=null || anchor!=null && (points[0].weight+points[1].weight+points[2].weight+points[3].weight)>0)
                normal.set(v[1]).sub(v[0]).cross(scratch.set(v[3]).sub(v[0]));
            else matrix.transformDirection(face.normal,normal);
            if (normal.lengthSquared()<1e-12f) return;
            normal.normalize();
            if (inside==4) {
                for (int i=0;i<4;i++) {
                    var 点=points[i];
                    if(显色==0) vertex(v[i],点.u,点.v,glowing?tint[i]:-1);
                    // 顶点色携带底色与投入，UV1 是静止模型坐标，UV2 存瞬时负荷、过渡、相位与材质标志。
                    else out.addVertex(pose,v[i]).setColor(底色|((显色>>16&255)<<24)).setUv(点.u,点.v)
                            .setUv1(Math.round(点.pos.x*坐标比例),Math.round(点.pos.y*坐标比例))
                            .setUv2(显色&65535,时间|((显色&0x02000000)>>>10)).setNormal(pose,normal.x,normal.y,normal.z);
                }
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
        void send(int i) { vertex(poly[i],us[i],vs[i],-1); }
        void vertex(Vector3f p,float u,float v,int color) {
            out.addVertex(pose,p).setColor(color).setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(pose,normal.x,normal.y,normal.z);
        }
    }
}
