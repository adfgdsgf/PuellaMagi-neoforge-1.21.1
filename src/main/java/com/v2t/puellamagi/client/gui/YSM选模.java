package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** 使用 YSM 自己注册的界面入口，保持其新版/旧版菜单设置。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class YSM选模 {
    private static final String MOD="yes_steve_model";
    private static Screen origin;
    private static String menuPackage;
    private static final class Runtime { static final boolean available=probe(); }

    private static boolean probe() {
        if (!ModList.get().isLoaded(MOD)) return false;
        try {
            return Boolean.TRUE.equals(Class.forName("com.elfmcys.yesstevemodel.YesSteveModel")
                    .getMethod("isAvailable").invoke(null));
        } catch (ReflectiveOperationException | LinkageError e) {
            PuellaMagi.LOGGER.warn("YSM 运行时不可用",e);
            return false;
        }
    }
    static boolean 可用() { return Runtime.available; }

    static boolean 打开(Screen parent) {
        var mc=Minecraft.getInstance();
        if (!可用() || mc.player==null) return false;
        try {
            var pause=new PauseScreen(true);
            pause.init(mc,parent.width,parent.height);
            for (var widget:pause.children()) {
                if (!(widget instanceof Button b) || !b.active ||
                        !(b.getMessage().getContents() instanceof TranslatableContents text)
                        || !text.getKey().equals("gui."+MOD+".skin")) continue;
                b.onPress();
                if (mc.screen==null || mc.screen==parent) return false;
                origin=parent;
                menuPackage=mc.screen.getClass().getPackageName();
                return true;
            }
        } catch (RuntimeException | LinkageError e) {
            PuellaMagi.LOGGER.warn("YSM 选模入口不可用",e);
        }
        return false;
    }

    @SubscribeEvent public static void returning(ScreenEvent.Opening event) {
        if (origin==null) return;
        var next=event.getNewScreen();
        if (next!=null && next.getClass().getPackageName().equals(menuPackage)) return;
        var parent=origin;
        origin=null;
        if ((next==null || next instanceof PauseScreen) && Minecraft.getInstance().player!=null)
            event.setNewScreen(parent);
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { origin=null; }
}
