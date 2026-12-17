package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.core.event.adaptation.火焰适应事件;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.adaptation.适应时长规则;
import com.v2t.puellamagi.system.adaptation.适应管理器;
import com.v2t.puellamagi.system.adaptation.content.survival.生存适应内容;
import com.v2t.puellamagi.system.recovery.通用回血处理器;
import com.v2t.puellamagi.core.config.适应配置;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** 只转发服务端时钟和会话结束，不承担现象识别。 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class 适应事件 {
    private 适应事件() {}
    @SubscribeEvent
    public static void 玩家tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer 玩家) {
            适应管理器.tick(玩家);
            long 基础间隔tick = 适应配置.获取生命恢复间隔tick();
            double 基础回血量 = 适应管理器.获取生效数值(玩家)
                    .getOrDefault(生存适应内容.成果_生命恢复, 0.0D);
            double 强化进度 = 适应管理器.获取生命恢复进度(玩家);
            long 间隔tick = 适应时长规则.计算生命恢复间隔tick(
                    强化进度, 基础间隔tick, 适应配置.获取生命恢复最低间隔tick());
            if (玩家.tickCount % 间隔tick == 0L) {
                double 回血量 = 适应时长规则.计算生命恢复单次量(
                        基础回血量, 基础间隔tick, 间隔tick);
                通用回血处理器.执行(玩家, (float) 回血量);
            }
        }
    }
    @SubscribeEvent
    public static void 玩家下线(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer 玩家) {
            火焰适应事件.清理玩家运行态(玩家.getUUID());
            com.v2t.puellamagi.system.adaptation.临界保护状态.清理玩家(玩家.getUUID());
            适应管理器.释放离线(玩家);
        }
    }
    @SubscribeEvent
    public static void 服务器关闭(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        火焰适应事件.清理全部运行态();
        com.v2t.puellamagi.system.adaptation.临界保护状态.清理全部();
        适应管理器.清理运行态();
    }

    @SubscribeEvent
    public static void 玩家登录(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer 玩家) 适应管理器.恢复上线(玩家);
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void 玩家死亡(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer 玩家) {
            com.v2t.puellamagi.system.adaptation.临界保护状态.清理玩家(玩家.getUUID());
            new com.v2t.puellamagi.system.skill.impl.适应技能().请求关闭(玩家, 玩家.level(),
                    com.v2t.puellamagi.api.技能关闭原因.死亡);
        }
    }

    @SubscribeEvent
    public static void 开始追踪(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer 观察者 && event.getTarget() instanceof ServerPlayer 目标) {
            com.v2t.puellamagi.foundation.network.网络工具.发送给玩家(观察者,
                    new com.v2t.puellamagi.core.network.packets.s2c.法轮状态包(目标.getUUID(), 适应管理器.是否开启(目标)));
        }
    }
}
