package com.v2t.puellamagi.client.heartseed;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.常量;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class 前臂丝线层 extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private 前臂丝线层(PlayerRenderer renderer) { super(renderer); }

    @SubscribeEvent
    public static void 注册(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) renderer.addLayer(new 前臂丝线层(renderer));
        }
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p,
                                 float swing, float amount, float partial, float age, float yaw, float pitch) {
        if (!丝线光绘.可见(p)) return;
        var model = getParentModel();
        前臂缠丝.原版(p, true, model.leftArm, pose, buffers);
        前臂缠丝.原版(p, false, model.rightArm, pose, buffers);
    }
}
