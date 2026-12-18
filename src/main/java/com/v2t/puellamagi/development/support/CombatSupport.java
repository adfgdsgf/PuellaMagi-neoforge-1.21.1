package com.v2t.puellamagi.development.support;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.v2t.puellamagi.client.destruction.*;
import com.v2t.puellamagi.常量;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import java.util.Map;
import java.util.WeakHashMap;

/** Local development preview. No entity writes, packets, AI changes or background physics. */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class CombatSupport {
    private static final Map<LivingEntity,CombatSupport> active=new WeakHashMap<>();
    private static boolean enabled=!FMLEnvironment.production;
    private final GroundPose pose=new GroundPose();
    private Object revision;
    private Object model;
    private RetainedShape shape;
    private int lastTick=Integer.MIN_VALUE;

    @SubscribeEvent
    public static void render(残缺姿态事件 event) {
        LivingEntity entity=event.实体;
        if (!enabled || !entity.isAlive() || entity.isPassenger() || entity.isSleeping()
                || entity.isInWaterOrBubble() || entity.isFallFlying() || entity.isNoGravity()) return;
        active.computeIfAbsent(entity,e->new CombatSupport()).apply(event);
    }

    private void apply(残缺姿态事件 event) {
        var entity=event.实体;
        var snapshot=残缺网格缓存.版本(entity.getId());
        if (revision!=snapshot || model!=event.映射) {
            revision=snapshot;
            model=event.映射;
            shape=new RetainedShape(event);
        }
        if (lastTick!=entity.tickCount) {
            var current=shape.sample(event.局部矩阵);
            if (current==null) return;
            var floor=new Footprint(entity,event.插值);
            pose.tick(current,(float)entity.getGravity(),floor.empty()?null:floor);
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
        if (event.getLevel().isClientSide()) active.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        active.clear();
    }

    @SubscribeEvent
    public static void commands(RegisterClientCommandsEvent event) {
        if (FMLEnvironment.production) return;
        event.getDispatcher().register(Commands.literal("cutpose")
                .then(Commands.argument("enabled",BoolArgumentType.bool()).executes(context->{
                    enabled=BoolArgumentType.getBool(context,"enabled");
                    if (!enabled) active.clear();
                    context.getSource().sendSuccess(()->Component.literal(enabled?"残缺姿态已开启":"残缺姿态已关闭"),false);
                    return 1;
                })));
    }
}
