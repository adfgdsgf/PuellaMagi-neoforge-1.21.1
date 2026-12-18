package com.v2t.puellamagi.client.animation;

import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import com.v2t.puellamagi.system.destruction.身体死亡;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** 死亡后短暂延后显示。死亡、按键解锁和重生仍由原版界面推进。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 切割死亡镜头 {
    private static 切割死亡镜头 当前;
    private final long 开始=net.minecraft.Util.getMillis();
    private final DeathScreen screen;
    private final LocalPlayer player;
    private 切割死亡镜头(DeathScreen screen, LocalPlayer p) {
        this.screen=screen;
        player=p;
        视线交接.死亡(p);
    }

    public static void 确认(int id) {
        var mc=Minecraft.getInstance();
        if (mc.player!=null && mc.player.getId()==id && mc.screen instanceof DeathScreen death)
            当前=new 切割死亡镜头(death,mc.player);
    }

    public static boolean 生效() {
        if (当前==null) return false;
        var mc=Minecraft.getInstance();
        if (mc.player!=当前.player || mc.screen!=当前.screen) 当前=null;
        return 当前!=null;
    }

    private static boolean 等待显示() {
        return 生效() && net.minecraft.Util.getMillis()-当前.开始 < 身体死亡.观察时长.toMillis();
    }

    @SubscribeEvent public static void 界面(ScreenEvent.Render.Pre event) {
        if (等待显示() && event.getScreen()==当前.screen) event.setCanceled(true);
    }
    @SubscribeEvent public static void 鼠标(ScreenEvent.MouseButtonPressed.Pre event) {
        if (等待显示() && event.getScreen()==当前.screen) event.setCanceled(true);
    }
    @SubscribeEvent public static void 键盘(ScreenEvent.KeyPressed.Pre event) {
        if (等待显示() && event.getScreen()==当前.screen) event.setCanceled(true);
    }
    @SubscribeEvent public static void HUD(RenderGuiEvent.Pre event) {
        if (等待显示()) event.setCanceled(true);
    }
    @SubscribeEvent public static void 离开(ClientPlayerNetworkEvent.LoggingOut event) { 当前=null; }

}
