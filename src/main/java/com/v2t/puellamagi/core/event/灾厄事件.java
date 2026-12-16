// 文件路径: src/main/java/com/v2t/puellamagi/core/event/灾厄事件.java

package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.system.ability.calamity.灾厄调度器;
import com.v2t.puellamagi.system.ability.calamity.灾厄标记同步器;
import com.v2t.puellamagi.system.ability.calamity.易损管理器;
import com.v2t.puellamagi.常量;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * 灾厄系统的服务端 tick 驱动
 *
 * 灾厄发作基于全局标记表（跨玩家），因此用 ServerTickEvent 驱动，
 * 而非挂在 per-玩家的 PlayerTickEvent 上。
 *
 * 按 灾厄调度器.调度周期 降采样，减小开销。
 * 本类只做"按周期转发给调度器"，不含业务逻辑（各司其职）。
 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class 灾厄事件 {

    /** 标记 HUD 同步周期（tick）。比调度周期短得多，让头顶标记位置跟手、不卡顿 */
    private static final int 标记同步周期 = 2;

    /** 调度/易损用的降采样计数（发作判定与累积不需要高频，省开销） */
    private static int 调度计数 = 0;
    /** 标记同步用的独立高频计数（与调度解耦，单独提频） */
    private static int 同步计数 = 0;

    @SubscribeEvent
    public static void 服务端Tick(ServerTickEvent.Post event) {

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        // —— 标记 HUD 同步（高频，独立计数）——
        // 目标会移动，HUD 头顶位置必须跟手，故用更短周期，不跟调度器一起降采样。
        同步计数++;
        if (同步计数 >= 标记同步周期) {
            同步计数 = 0;
            灾厄标记同步器.驱动(server);
        }

        // —— 调度 + 易损（低频降采样）——
        // 发作判定/易损累积不需要每tick，按调度周期降采样省开销。
        调度计数++;
        if (调度计数 < 灾厄调度器.调度周期) return;
        调度计数 = 0;

        灾厄调度器.tick(server);
        易损管理器.驱动(server);
    }
}
