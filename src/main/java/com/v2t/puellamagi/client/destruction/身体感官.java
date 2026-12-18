package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.api.destruction.身体机能;
import com.v2t.puellamagi.client.animation.视线交接;
import com.v2t.puellamagi.system.restriction.身体限制来源;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public final class 身体感官 {
    private 身体感官() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void 步行(MovementInputUpdateEvent event) {
        var p = event.getEntity();
        if (!身体限制来源.生效(p) || 身体机能.读取(p).下肢() > 0) return;
        var input = event.getInput();
        input.forwardImpulse = input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = false;
    }

    /** 世界绘制完成后、所有 HUD 图层之前，只遮挡玩家本人的视野。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 手部(net.neoforged.neoforge.client.event.RenderHandEvent event) {
        var p = Minecraft.getInstance().player;
        if (!身体限制来源.生效(p)) return;
        var side = event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                ? p.getMainArm() : p.getMainArm().getOpposite();
        if (身体机能.读取(p).手部(side) <= 0) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 视野(RenderGuiEvent.Pre event) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (mc.getCameraEntity() != p || mc.screen instanceof DeathScreen || !身体限制来源.生效(p)) return;
        double 视力 = 视线交接.视力(身体机能.读取(p).视力());
        int 不透明度 = (int) Math.round(255 * (1 - 视力));
        if (不透明度 == 0) return;
        var gui = event.getGuiGraphics();
        gui.fill(0, 0, gui.guiWidth(), gui.guiHeight(), 不透明度 << 24);
    }
}
