package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.foundation.rope.联合张力;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.bus.api.EventPriority;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** 各玩家的布线共享本世界同一刻的位移。先采集全部约束，统一求解后才影响实体与会话。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 布线结算 {
    private record 任务(ServerPlayer 玩家, 丝线 状态, BooleanSupplier 有效, Consumer<丝线> 完成) {
        boolean 可用(ServerLevel level) {
            return 有效.getAsBoolean() && 玩家.level() == level && 玩家.isAlive() && !玩家.isRemoved();
        }
    }
    private final Map<布线控制,任务> 待办 = new LinkedHashMap<>();

    static void 登记(ServerPlayer p, 布线控制 control, 丝线 state, BooleanSupplier valid, Consumer<丝线> done) {
        p.serverLevel().getData(ModCapabilities.待算布线).待办.put(control,new 任务(p,state,valid,done));
    }

    // ServerPlayer.doTick 在世界更新之后的连接阶段才运行，必须等本刻所有玩家都完成登记。
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void 结算(ServerTickEvent.Post event) {
        for (var level : event.getServer().getAllLevels()) 结算(level);
    }

    private static void 结算(ServerLevel level) {
        var queue = level.getExistingData(ModCapabilities.待算布线).orElse(null);
        if (queue == null) return;
        level.removeData(ModCapabilities.待算布线);
        var batch = new 联合张力();
        var finishes = new ArrayList<Runnable>();
        queue.待办.forEach((control, task) -> {
            if (!task.可用(level)) return;
            var next = control.采样(task.玩家,task.状态,batch);
            finishes.add(() -> {
                if (task.可用(level)) task.完成.accept(next.get());
            });
        });
        batch.求解();
        finishes.forEach(Runnable::run);
    }
}
