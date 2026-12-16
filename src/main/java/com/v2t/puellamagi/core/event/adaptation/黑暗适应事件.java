package com.v2t.puellamagi.core.event.adaptation;

import com.v2t.puellamagi.core.config.适应配置;
import com.v2t.puellamagi.system.adaptation.content.darkness.随身光源;
import com.v2t.puellamagi.system.adaptation.content.darkness.黑暗适应内容;
import com.v2t.puellamagi.system.adaptation.evidence.环境适应证据;
import com.v2t.puellamagi.system.adaptation.适应管理器;
import com.v2t.puellamagi.常量;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class 黑暗适应事件 {
    private 黑暗适应事件() {}

    @SubscribeEvent
    public static void 玩家环境(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer 玩家) || !玩家.isAlive() || !适应管理器.是否开启(玩家)) return;
        var 状态 = 适应管理器.获取状态(玩家, 黑暗适应内容.现象ID);
        if (状态.isPresent()) {
            黑暗适应内容.维护效果(玩家, 状态.get());
            return;
        }
        // 首次遭遇后由适应时钟接管，随身光源改变环境亮度也不会反复开关。
        int 亮度 = 玩家.level().getMaxLocalRawBrightness(BlockPos.containing(玩家.getEyePosition()));
        环境适应证据.从光照提取(亮度, 适应配置.黑暗亮度上限.get())
                .ifPresent(证据 -> 适应管理器.遭遇(玩家, 证据));
    }

    @SubscribeEvent
    public static void 切换维度(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer 玩家) 黑暗适应内容.释放表现(玩家);
    }

    @SubscribeEvent
    public static void 玩家离线(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer 玩家) 黑暗适应内容.释放表现(玩家);
    }

    @SubscribeEvent
    public static void 服务器停止(ServerStoppingEvent event) {
        随身光源.清理全部();
    }
}
