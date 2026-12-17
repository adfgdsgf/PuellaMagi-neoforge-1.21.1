package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.mixin.access.HandRenderAccess;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.MapItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/** 只补画原版略过的空副手，沿用玩家皮肤和变身外观的手臂渲染。 */
@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public final class 丝线副手 {
    private 丝线副手() {}

    @SubscribeEvent
    public static void 绘制(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.OFF_HAND || !event.getItemStack().isEmpty()) return;
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || p.isScoping() || !丝线光绘.可见(p) || p.getMainHandItem().getItem() instanceof MapItem) return;
        var pose = 丝线手位.读取(p);
        if (pose.引线侧() == p.getMainArm()) return;
        var stack = event.getPoseStack();
        var renderer = (HandRenderAccess) mc.getEntityRenderDispatcher().getItemInHandRenderer();
        stack.pushPose();
        try {
            renderer.puellamagi$renderArm(stack, event.getMultiBufferSource(), event.getPackedLight(),
                    event.getEquipProgress(), event.getSwingProgress(), pose.引线侧());
        } finally {
            stack.popPose();
        }
    }
}
