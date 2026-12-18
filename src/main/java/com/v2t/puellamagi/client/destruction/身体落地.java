package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.foundation.physics.着地姿态;
import com.v2t.puellamagi.常量;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import java.util.Map;
import java.util.WeakHashMap;

/** 复用受损本体的剩余体积、支撑范围与角运动，不改变死亡计时或实体位置。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 身体落地 {
    private static final Map<LivingEntity,身体落地> active=new WeakHashMap<>();
    private static final java.util.Set<Integer> 已交接=new java.util.HashSet<>();

    static void 接替(int id) { 已交接.add(id); }

    @SubscribeEvent
    public static void 隐藏原身(net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<?,?> event) {
        if (!已交接.isEmpty() && 已交接.contains(event.getEntity().getId()) && 接管倒地(event.getEntity()))
            event.setCanceled(true);
    }

    /** 第一人称不绘制自身。独立补采新伤与死亡几何，使掉落件生成与观看视角无关。 */
    @SubscribeEvent public static void 本体几何(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage()!=net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc=net.minecraft.client.Minecraft.getInstance();
        var p=mc.player;
        if (p==null || 残缺客户端缓存.获取(p.getId())==null) return;
        boolean needsPose=mc.options.getCameraType().isFirstPerson() && 缺少支撑(p)
                && (!active.containsKey(p) || active.get(p).lastTick!=p.tickCount);
        if (!needsPose && !几何捕获器.需要采集(p.getId(),接管倒地(p))) return;
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        mc.getEntityRenderDispatcher().getRenderer(p).render(p,p.getYRot(),partial,
                new com.mojang.blaze3d.vertex.PoseStack(),new 顶点捕获缓冲源(),0);
    }

    private static boolean 缺少支撑(LivingEntity e) {
        return e instanceof net.minecraft.world.entity.player.Player player && !player.isDeadOrDying()
                && com.v2t.puellamagi.api.destruction.身体机能.读取(player).下肢()<1;
    }

    /** 本体保留眼睛时，沿用模型着地变换，避免眼睛悬在站立高度。 */
    public static net.minecraft.world.phys.Vec3 眼位变化(LivingEntity p,float partial) {
        var state=active.get(p);
        if (state==null || !缺少支撑(p)) return net.minecraft.world.phys.Vec3.ZERO;
        var eye=new org.joml.Vector3f(0,p.getEyeHeight(),0);
        var shift=state.pose.matrix(partial).transformPosition(new org.joml.Vector3f(eye)).sub(eye);
        float yaw=net.minecraft.util.Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot);
        return new net.minecraft.world.phys.Vec3(shift.rotateY((180-yaw)*net.minecraft.util.Mth.DEG_TO_RAD));
    }

    private boolean released;
    private final 着地姿态 pose=new 着地姿态();
    private Object revision;
    private Object model;
    private 剩余形体 shape;
    private int lastTick=Integer.MIN_VALUE;

    public static boolean 接管倒地(LivingEntity e) {
        return e.deathTime>0 && !e.isAlive() && 残缺客户端缓存.获取(e.getId())!=null
                && !残肢渲染上下文.是否残肢模式();
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void render(残缺姿态事件 event) {
        var entity=event.实体;
        boolean dead=接管倒地(entity);
        if (!dead && !event.需要物理() && !缺少支撑(entity)) {
            active.remove(entity);
            return;
        }
        active.computeIfAbsent(entity,e->new 身体落地()).apply(event,dead);
    }

    private void apply(残缺姿态事件 event,boolean dead) {
        var entity=event.实体;
        var snapshot=残缺网格缓存.版本(entity.getId());
        if (revision!=snapshot || model!=event.映射) {
            revision=snapshot;
            model=event.映射;
            shape=new 剩余形体(event);
        }
        if (lastTick!=entity.tickCount) {
            var current=shape.sample(event.局部矩阵);
            if (current==null) return;
            if (dead && !released) {
                float yaw=net.minecraft.util.Mth.rotLerp(event.插值,entity.yBodyRotO,entity.yBodyRot);
                var velocity=entity.getDeltaMovement().toVector3f();
                var delta=entity.position().subtract(entity.xo,entity.yo,entity.zo).toVector3f();
                if (delta.lengthSquared()>velocity.lengthSquared()) velocity=delta;
                velocity.rotateY((float)Math.toRadians(yaw-180));
                pose.失稳(current,velocity);
                released=true;
            }
            var floor=new 地面支撑范围(entity,event.插值);
            float support=!dead && entity instanceof net.minecraft.world.entity.player.Player player
                    ? (float)com.v2t.puellamagi.api.destruction.身体机能.读取(player).下肢() : 0;
            pose.tick(current,(float)entity.getGravity(),floor.empty()?null:floor,support);
            lastTick=entity.tickCount;
        }
        event.应用(pose.matrix(event.插值));
    }

    @SubscribeEvent
    public static void expire(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        if (!active.isEmpty()) active.keySet().removeIf(e->e.isRemoved() || 残缺客户端缓存.获取(e.getId())==null);
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            if (event.getEntity() instanceof com.v2t.puellamagi.system.destruction.残肢实体 piece)
                残肢碎块缓存.释放(piece);
            active.remove(event.getEntity());
            已交接.remove(event.getEntity().getId());
        }
    }

    @SubscribeEvent
    public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        active.clear();
        已交接.clear();
    }

}
