package com.v2t.puellamagi.diagnostic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.v2t.puellamagi.client.destruction.模型部件映射器;
import com.v2t.puellamagi.client.destruction.顶点捕获缓冲源;
import com.v2t.puellamagi.mixin.access.ModelPartAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.*;

/** 实际绘制的实例由部件对象和同批次出现顺序区分。名字只写到独立核对表。 */
public final class FrameCapture {
    public static FrameCapture current;
    private final IdentityHashMap<Object,Integer> ids = new IdentityHashMap<>();
    private final IdentityHashMap<Object,Integer> copies = new IdentityHashMap<>();
    private final IdentityHashMap<Object,String> labels;

    private final EntityRenderer<? super LivingEntity> renderer;
    private final String name;
    private VertexConsumer pass;
    private boolean probingHand;
    private int hand;
    private final List<Part> parts = new ArrayList<>();
    public record Part(String id,int source,String label,float[] coords) {}
    public record Frame(String scenario,String input,int tick,int hand,List<Part> parts) {}

    FrameCapture(Minecraft client,LivingEntity sample,String name) throws ReflectiveOperationException {
        renderer=client.getEntityRenderDispatcher().getRenderer(sample);
        labels=new IdentityHashMap<>();
        if (!(renderer instanceof LivingEntityRenderer<?,?>)) index(findModel(renderer));
        this.name=name;
    }

    private EntityModel<?> indexed;
    private void index(EntityModel<?> model) {
        if (indexed==model) return;
        indexed=model;
        labels.putAll(模型部件映射器.获取组合映射(model,List.of()).名字映射());
        for (var field:model.getClass().getDeclaredFields()) {
            if (field.getType().isPrimitive() || java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
            try {
                if (field.trySetAccessible()) labels.putIfAbsent(field.get(model),field.getName());
            } catch (IllegalAccessException ignored) { /* 名称缺失不影响匿名采样 */ }
        }
    }

    private static EntityModel<?> findModel(Object renderer) throws ReflectiveOperationException {
        for (Class<?> c=renderer.getClass();c!=null;c=c.getSuperclass())
            for (var field:c.getDeclaredFields()) if (EntityModel.class.isAssignableFrom(field.getType())) {
                field.setAccessible(true);
                if (field.get(renderer) instanceof EntityModel<?> value) return value;
            }
        throw new IllegalArgumentException("No model on "+renderer);
    }

    public void handLayer(boolean active) { probingHand=active; }

    private Set<Integer> hidden=Set.of();
    public boolean excluded(Object part) { return hidden.contains(ids.getOrDefault(part,-1)); }

    // 只在提交当前几何时过滤，动画、子节点变换及持物层仍然执行。
    Frame masked(LivingEntity e,int source) {
        return masked(e,Set.of(source));
    }

    Frame masked(LivingEntity e,Set<Integer> sources) {
        hidden=sources;
        try { return render(e,"masked",0); }
        finally { hidden=Set.of(); }
    }

    private int shifted;
    private int applications;
    private final Map<HumanoidArm,float[]> poses=new EnumMap<>(HumanoidArm.class);
    record Reading(int source,int applications,Map<HumanoidArm,float[]> items) {}

    Reading measure(LivingEntity e,int source) {
        shifted=source;
        applications=0;
        poses.clear();
        try {
            render(e,"measure",0);
            return new Reading(source,applications,Map.copyOf(poses));
        } finally { shifted=0; }
    }

    public void itemPose(HumanoidArm arm,PoseStack pose) {
        poses.put(arm,pose.last().pose().get(new float[16]));
    }

    public void anchor(Object part,PoseStack stack) {
        int id=ids.getOrDefault(part,-1);
        if (probingHand) hand=id;
        if (shifted==id) {
            // 仅修改本次绘制的局部矩阵，不修改共享模型或玩家。
            stack.translate(1f/16,0,0);
            applications++;
        }
    }
    public void part(ModelPart part,Matrix4f pose,VertexConsumer out) {
        var boxes=((ModelPartAccessor)(Object)part).puella$getCubes();
        geometry(part,pose,out,boxes.stream().map(c->new Bounds(c.minX,c.minY,c.minZ,c.maxX,c.maxY,c.maxZ)).toList());
    }

    public record Bounds(float minX,float minY,float minZ,float maxX,float maxY,float maxZ) {}
    public void geometry(Object part,Matrix4f pose,VertexConsumer out,List<Bounds> boxes) {
        if (boxes.isEmpty()) return;
        if (pass==null) {
            pass=out;
            // 只有渲染器开始绘制时，本次选用的模型才确定。
            if (renderer instanceof LivingEntityRenderer<?,?> living) index(living.getModel());
        }
        if (pass!=out) return; // 隔离装备、眼睛发光、外壳等附加渲染批次
        int id=ids.computeIfAbsent(part,p->ids.size()+1);
        int index=copies.merge(part,1,Integer::sum);
        float[] v=new float[boxes.size()*24];
        int i=0;
        for (var cube:boxes) for (int k=0;k<8;k++) {
            var point=new Vector3f((k&1)==0?cube.minX:cube.maxX,(k&2)==0?cube.minY:cube.maxY,(k&4)==0?cube.minZ:cube.maxZ);
            pose.transformPosition(point.mul(1f/16));
            v[i++]=point.x; v[i++]=point.y; v[i++]=point.z;
        }
        parts.add(new Part(id+"."+index,id,labels.getOrDefault(part,"?"),v));
    }

    Frame render(LivingEntity entity,String input,int tick) {
        parts.clear(); copies.clear(); pass=null; hand=0;
        current=this;
        try {
            renderer.render(entity,0,1,new PoseStack(),new 顶点捕获缓冲源(),0xf000f0);
        } finally { current=null; probingHand=false; }
        if (parts.isEmpty() && hidden.isEmpty()) throw new IllegalStateException("No geometry for "+name);
        return new Frame(name,input,tick,hand,List.copyOf(parts));
    }
}
