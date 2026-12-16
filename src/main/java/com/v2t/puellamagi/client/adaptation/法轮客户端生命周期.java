package com.v2t.puellamagi.client.adaptation;

import com.v2t.puellamagi.常量;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** 法轮客户端运行态生命周期。 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class 法轮客户端生命周期 {
    private 法轮客户端生命周期() {
    }

    @SubscribeEvent
    public static void 推进动画(ClientTickEvent.Post event) {
        if (net.minecraft.client.Minecraft.getInstance().level != null
                && !net.minecraft.client.Minecraft.getInstance().isPaused()) {
            var 世界 = net.minecraft.client.Minecraft.getInstance().level;
            客户端法轮缓存.tick(ID -> {
                var 实体 = 世界.getPlayerByUUID(ID);
                if (实体 != null) {
                    世界.playLocalSound(实体.getX(), 实体.getEyeY(), 实体.getZ(),
                            com.v2t.puellamagi.core.registry.ModSounds.法轮旋转.get(),
                            net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F, false);
                }
            });
        }
    }

    @SubscribeEvent
    public static void 断开连接(ClientPlayerNetworkEvent.LoggingOut event) {
        客户端法轮缓存.清理全部();
        客户端火焰遮罩缓存.清除();
    }
}
