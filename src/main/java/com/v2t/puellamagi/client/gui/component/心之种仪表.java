package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.foundation.client.ui.界面外观.图块;
import com.v2t.puellamagi.system.heartseed.开华阶段;
import com.v2t.puellamagi.system.heartseed.心之种读数;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.常量;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.util.EnumMap;

/** 四层原画共用项目的图块采样。纹理坐标按原稿标注，HUD 缩放只作用于最终布局。 */
@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class 心之种仪表 {
    public static final int 宽 = 182, 高 = 38;
    private static final int 左 = 48, 右 = 宽 - 9, 数值宽 = 36;
    private static final int 蓝 = 0xFF86E5FF, 金 = 0xFFFFCE86, 红 = 0xFFFF9099;
    private static final 图块 外框 = new 图块(资源工具.GUI纹理("heart_seed/heart_frame"), 2172, 724, 16, 155, 2140, 399, 0);
    private static final 斜端进度条 进度条 = new 斜端进度条(
            new 图块(资源工具.GUI纹理("heart_seed/heart_track"), 2172, 724, 0, 346, 2172, 32, 42),
            8, 24, 38, 23);
    private static final 图块 魔力条 = 填充("heart_mana"), 出力条 = 填充("heart_output");

    private static final EnumMap<开华阶段, 晶体徽记> 徽记 = new EnumMap<>(开华阶段.class);

    private 心之种仪表() {}

    @SubscribeEvent
    public static void 注册着色器(RegisterShadersEvent event) { 晶体着色器.注册(event); }

    @SubscribeEvent
    public static void 注册资源重载(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            徽记.clear();
            for (var stage : 开华阶段.values()) {
                var id = 资源工具.GUI纹理("heart_seed/heart_" + stage.标识());
                manager.getResource(id).ifPresent(resource -> 徽记.put(stage, 晶体徽记.加载(id, resource)));
            }
        });
    }

    private static 图块 填充(String name) {
        return new 图块(资源工具.GUI纹理("heart_seed/" + name), 1920, 96, 0, 24, 1920, 48, 0);
    }

    public static void 绘制(GuiGraphics g, Font font, 心之种读数 data, boolean preview) {
        外框.显示(g, 0, 0, 宽, 高, 1, 1);
        徽座(g, font, data, preview);
        行(g, font, 8, data.魔力(), 魔力条, 蓝);
        var load = data.出力();
        行(g, font, 22, load, 出力条, load.上限() > 0 && load.空余() == 0 ? 红 : 金);
    }

    public static void 绘制种子(GuiGraphics g,开华阶段 阶段,int x,int y,int 边长) {
        var 图=徽记.getOrDefault(阶段,徽记.get(开华阶段.种));
        if(图!=null) 晶体着色器.绘制徽记(g,图,x-边长/2,y-边长/2,边长,0);
    }

    static 晶体徽记 徽记(开华阶段 阶段) { return 徽记.get(阶段); }

    private static void 徽座(GuiGraphics g, Font font, 心之种读数 data, boolean preview) {
        var icon = 徽记(data.阶段());
        float damage = data.损伤比例();
        if (icon != null) {
            晶体着色器.绘制徽记(g, icon, 15, 6, 24, damage);
            return;
        }
        // 暂无本阶原画时仍能辨认阶段，沿用种的晶体展示损伤。
        var stage = Component.translatable("gui.puellamagi.heart.stage", data.阶段().名称());
        var seed = 徽记.get(开华阶段.种);
        if (seed != null) {
            晶体着色器.绘制徽记(g, seed, 19, 5, 16, damage);
            文字(g, font, stage, 16, 21, 22, 金);
        } else {
            文字(g, font, stage, 15, preview ? 9 : 14, 24, damage > 0 ? 红 : 金);
            if (preview) 文字(g, font, Component.translatable("gui.puellamagi.heart.preview"), 16, 20, 22, 蓝);
        }
    }

    private static void 行(GuiGraphics g, Font font, int y, 心之种读数.刻度 gauge, 图块 fill, int color) {
        int width = 右 - 左 - 数值宽 - 3;
        进度条.绘制(g, 左, y, width, 8, fill, gauge.比例());
        var count = Component.literal(数字(gauge.当前()) + "/" + 数字(gauge.上限()));
        文字(g, font, count, 右 - 数值宽, y, 数值宽, color);
    }

    private static String 数字(float n) {
        int tenth = Math.round(n * 10);
        return tenth % 10 == 0 ? Integer.toString(tenth / 10) : Float.toString(tenth / 10f);
    }

    private static void 文字(GuiGraphics g, Font font, Component text, int x, int y, int width, int color) {
        int length = font.width(text);
        float scale = Math.min(1f, (float) width / Math.max(1, length));
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + (width - scale * length) / 2, y + (1 - scale) * font.lineHeight / 2, 0);
        pose.scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color);
        pose.popPose();
    }
}
