package com.v2t.puellamagi.diagnostic;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent.LivingJumpEvent;
import java.util.*;
import com.v2t.puellamagi.mixin.diagnostic.MobProbeAccess;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.minecraft.world.phys.EntityHitResult;

/** 仅观察已登记的实验对象。一次 AI 调用、一次投射物生成、一次伤害分别有独立证据。 */
@EventBusSubscriber(modid="puellamagi")
public final class ActionTrace implements AutoCloseable {
    private static final ThreadLocal<Map<Object,ActionTrace>> ACTIVE=new ThreadLocal<>();
    private static final ThreadLocal<Scope> CURRENT=new ThreadLocal<>();
    private static final StackWalker WALKER=StackWalker.getInstance();
    private record Scope(Goal goal,Invocation invocation) {}
    private record Invocation(String goal, int id) {}
    private record Event(long time, String kind, String detail, InteractionHand hand, HumanoidArm arm, Integer token, Integer projectile, Invocation invocation,
                         List<String> stack) {}

    private final Mob actor;
    private Intervention.Probe probe;
    private HandHistory history;
    private boolean observing;

    private void sampleHands() {
        observing=true;
        try { history.sample(events.size()); }
        finally { observing=false; }
    }
    private final Vec3 destination;
    private double horizontalPath,ascent;
    private double nearest;
    private final double initialDistance;
    private final LivingEntity target;
    private final Set<Projectile> shots=Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Event> events=new ArrayList<>();
    private static int sequence;
    private final Specimens.State state;

    ActionTrace(Mob actor, LivingEntity target, Intervention.Probe probe) {
        this.actor=actor;
        this.probe=probe;
        destination=target.position();
        initialDistance=nearest=actor.position().subtract(destination).horizontalDistance();
        state=Specimens.State.observe(actor);
        this.target=target;
        if (ACTIVE.get()==null) ACTIVE.set(new IdentityHashMap<>());
        ACTIVE.get().put(actor,this);
    }

    void watchHands() {
        history=new HandHistory(actor);
        sampleHands();
    }

    void intervene(Intervention mode,HumanoidArm side) {
        history.mark(events.size());
        probe=new Intervention.Probe(actor,mode,Set.of(),side);
        sampleHands();
    }

    Intervention.Evidence evidence() { return probe.evidence(); }

    @SubscribeEvent public static void tick(EntityTickEvent.Post event) {
        var trace=find(event.getEntity());
        if (trace!=null && trace.history!=null) trace.sampleHands();
    }

    private static ActionTrace find(Object entity) {
        var map=ACTIVE.get();
        return map==null?null:map.get(entity);
    }

    public static boolean intercept(Object actor,Intervention entry) {
        return intercept(actor,entry,null);
    }

    public static boolean intercept(Object actor,Intervention entry,InteractionHand hand) {
        var trace=find(actor);
        if (trace==null || !trace.probe.intercept(entry,hand)) return false;
        if (hand!=null) trace.add("blocked",entry.name(),hand,null);
        return true;
    }

    public static boolean tracked(Object entity) { return find(entity)!=null; }

    public static void during(Goal goal, Runnable task) {
        if (ACTIVE.get()==null) {
            task.run();
            return;
        }
        var parent=CURRENT.get();
        CURRENT.set(new Scope(goal,new Invocation(goal.getClass().getName(),++sequence)));
        try { task.run(); }
        finally {
            if (parent==null) CURRENT.remove();
            else CURRENT.set(parent);
        }
    }

    public static void read(Object entity, InteractionHand hand, ItemStack stack) {
        if (CURRENT.get()==null) return;
        var trace=find(entity);
        if (trace!=null && !trace.observing)
            trace.add("read",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),hand,null,stack);
    }

    public static void hand(Object entity,String kind,InteractionHand hand) {
        var trace=find(entity);
        if (trace!=null) trace.add(kind,null,hand,null,kind.equals("using")?trace.actor.getUseItem():null);
    }

    public static void moved(Entity entity,MoverType type,Vec3 origin) {
        var delta=entity.position().subtract(origin);
        if (delta.lengthSqr()==0) return;
        var trace=find(entity);
        trace.horizontalPath+=delta.horizontalDistance();
        trace.ascent+=Math.max(0,delta.y);
        trace.nearest=Math.min(trace.nearest,entity.position().subtract(trace.destination).horizontalDistance());
        trace.add("move",type+" "+delta,null,null);
    }

    @SubscribeEvent public static void jumped(LivingJumpEvent event) {
        var trace=find(event.getEntity());
        if (trace!=null) trace.add("jump",event.getEntity().getDeltaMovement().toString(),null,null);
    }

    @SubscribeEvent public static void spawned(EntityJoinLevelEvent event) {
        if (ACTIVE.get()==null || !(event.getEntity() instanceof Projectile shot)) return;
        var trace=find(shot.getOwner());
        if (trace==null) return;
        trace.shots.add(shot);
        trace.add("launch",BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()).toString(),null,shot.getId());
    }

    @SubscribeEvent public static void impact(ProjectileImpactEvent event) {
        var shot=event.getProjectile();
        var trace=find(shot.getOwner());
        if (trace==null || !trace.shots.contains(shot)) return;
        var hit=event.getRayTraceResult();
        boolean target=hit instanceof EntityHitResult e && e.getEntity()==trace.target;
        trace.add("impact",target?"target":hit.getType().name(),null,shot.getId());
    }

    @SubscribeEvent public static void damaged(LivingDamageEvent.Post event) {
        var source=event.getSource();
        var trace=find(source.getEntity());
        if (trace==null || trace.target!=event.getEntity() || event.getNewDamage()<=0) return;
        var direct=source.getDirectEntity();
        trace.add("damage",source.getMsgId()+" "+event.getNewDamage(),null,
                direct instanceof Projectile shot ? shot.getId():null);
    }

    // 一次调用可能同时读取多个实体的状态。只归属到该实体自己的行动目标。
    private Invocation invocation() {
        var scope=CURRENT.get();
        if (scope==null) return null;
        var goals=((MobProbeAccess)actor).actionGoals().getAvailableGoals();
        for (var entry:goals) if (entry.getGoal()==scope.goal()) return scope.invocation();
        return null;
    }

    private void add(String kind,String detail,InteractionHand hand,Integer projectile) {
        add(kind,detail,hand,projectile,null);
    }

    private void add(String kind,String detail,InteractionHand hand,Integer projectile,ItemStack item) {
        var stack=WALKER.walk(frames -> frames.filter(f -> !f.getClassName().equals(ActionTrace.class.getName()))
                .map(f -> f.getClassName()+"."+f.getMethodName()).limit(18).toList());
        if (history!=null && hand!=null && !kind.equals("read")) sampleHands();
        var arm=hand==null?null:HandHistory.arm(actor,hand);
        Integer token=history!=null && item!=null ? history.token(item) : null;
        events.add(new Event(actor.level().getGameTime(),kind,detail,hand,arm,token,projectile,invocation(),stack));
    }

    record Round(Specimens.State state,List<Event> events,double horizontalPath,double approach,double ascent,HandHistory.Evidence hands) {
        Set<String> attackGoals() {
            var sources=new TreeSet<String>();
            for (var event:events) {
                if (event.invocation==null) continue;
                if (event.kind.equals("launch") || (event.kind.equals("damage") && event.projectile==null))
                    sources.add(event.invocation.goal);
            }
            return sources;
        }
    }

    Round snapshot() {
        if (history!=null) sampleHands();
        return new Round(state,List.copyOf(events),horizontalPath,initialDistance-nearest,ascent,
                history==null?null:history.evidence());
    }

    Collection<Projectile> projectiles() { return List.copyOf(shots); }

    @Override public void close() {
        var map=ACTIVE.get();
        map.remove(actor);
        if (map.isEmpty()) ACTIVE.remove();
    }
}
