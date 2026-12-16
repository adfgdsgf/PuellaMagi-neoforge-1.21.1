package com.v2t.puellamagi.client.adaptation;

import com.v2t.puellamagi.常量;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** 法轮客户端模型与玩家渲染层注册。 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class 法轮客户端事件 {
    static final ModelResourceLocation 法轮模型 = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "entity/mahoraga_dharma_wheel"));

    private 法轮客户端事件() {
    }

    @SubscribeEvent
    public static void 注册额外模型(ModelEvent.RegisterAdditional event) {
        event.register(法轮模型);
    }

    @SubscribeEvent
    public static void 注册玩家渲染层(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model 皮肤 : event.getSkins()) {
            PlayerRenderer 渲染器 = event.getSkin(皮肤);
            if (渲染器 != null) {
                渲染器.addLayer(new 玩家法轮渲染层(渲染器));
            }
        }
    }
}
