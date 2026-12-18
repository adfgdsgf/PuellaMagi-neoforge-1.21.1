package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.energy.脉冲干涉;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.魔力弹事件包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.List;

/** 每个服务端世界持有自己的短期队列，无实体、存档或逐刻位置包。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 魔力弹场 {
    private final ArrayDeque<魔力弹> 飞行中 = new ArrayDeque<>();
    // 同一服务端线程分配。即使队列销毁重建，也不复用仍在客户端散逸的编号。
    private static int 序号;

    public static boolean 正在凝聚(ServerPlayer 玩家) {
        var 世界 = 玩家.serverLevel();
        if (!世界.hasData(模组附件.魔力弹队列)) return false;
        long 时刻 = 世界.getGameTime();
        for (var 弹 : 世界.getData(模组附件.魔力弹队列).飞行中)
            if (弹.正在凝聚(玩家, 时刻)) return true;
        return false;
    }

    public static void 放出(ServerPlayer 玩家, double 投入) {
        放出(玩家, 投入, List.of(new 魔力弹道.分支(玩家.getLookAngle(), 1)));
    }

    static void 放出(ServerPlayer 玩家, double 投入, List<魔力弹道.分支> 各支) {
        var 世界 = 玩家.serverLevel();
        var 轨迹组 = 魔力弹道.布置(玩家.getEyePosition(), 心之种配置.射程.get(), 心之种配置.弹速.get(),
                投入, 玩家.getMainArm() == HumanoidArm.LEFT, 各支);
        var 队列 = 世界.getData(模组附件.魔力弹队列).飞行中;
        for (var 轨迹 : 轨迹组) {
            int 编号 = ++序号;
            队列.add(new 魔力弹(编号, 玩家, 轨迹, 心之种配置.威力.get()));
            网络工具.发送给追踪者和自己(玩家, 魔力弹事件包.起始(编号, 轨迹));
        }
        世界.playSound(null, 玩家.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .55f, 1.65f);
    }

    @SubscribeEvent
    public static void 推进(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel world) || !world.hasData(模组附件.魔力弹队列)) return;
        var queue = world.getData(模组附件.魔力弹队列).飞行中;
        // 只取本刻开始时的队列，命中回调中新生成的弹留到下一刻。
        var 在场 = new ArrayList<魔力弹>(queue.size());
        for (int i = queue.size(); i > 0; i--) {
            var 弹 = queue.removeFirst();
            if (!弹.来源有效(world)) continue;
            if (弹.已离手(world.getGameTime())) 在场.add(弹);
            else queue.addLast(弹);
        }
        脉冲干涉.推进(在场, 1);
        for (var 弹 : 在场) if (弹.余时() > 0) queue.addLast(弹);
        if (queue.isEmpty()) world.removeData(模组附件.魔力弹队列);
    }
}
