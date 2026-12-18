package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.network.packets.c2s.飞行调配包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.滑块外观;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.system.heartseed.飞行供给;
import com.v2t.puellamagi.system.heartseed.飞行调配;
import com.v2t.puellamagi.system.heartseed.飞行调配.方式;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import static com.v2t.puellamagi.client.heartseed.画板图元.*;

public final class 飞行调配界面 extends Screen {
    private enum 项 {
        速度("speed"), 起步("launch"), 变向("turn"), 刹停("brake");
        final String key;
        项(String key) { this.key = key; }
        int 读取(方式 v) {
            return switch (this) {
                case 速度 -> v.速度();
                case 起步 -> v.起步();
                case 变向 -> v.变向();
                case 刹停 -> v.刹停();
            };
        }
        方式 改为(方式 v, int n) {
            return switch (this) {
                case 速度 -> new 方式(n, v.起步(), v.变向(), v.刹停());
                case 起步 -> new 方式(v.速度(), n, v.变向(), v.刹停());
                case 变向 -> new 方式(v.速度(), v.起步(), n, v.刹停());
                case 刹停 -> new 方式(v.速度(), v.起步(), v.变向(), n);
            };
        }
    }

    private final Screen 上页;
    private final 飞行试样 试样 = new 飞行试样();
    private 飞行调配 方案;
    private boolean 疾飞;
    private 项 拖动;
    private int x, y, w, h, 分栏, 左端, 右端;

    public 飞行调配界面(Screen 上页) {
        super(文本("edit"));
        this.上页 = 上页;
    }

    private static Component 文本(String key) { return Component.translatable("flight." + key); }

    @Override protected void init() {
        if (方案 == null) 方案 = 飞行调配.读取(minecraft.player);
        w = Math.min(364, width - 8);
        h = Math.min(202, height - 8);
        x = (width - w) / 2;
        y = (height - h) / 2;
        分栏 = x + w * 43 / 100;
        左端 = 分栏 + 55;
        右端 = x + w - 43;
        拖动 = null;
    }

    private int 行(项 项目) { return y + 35 + (2 * 项目.ordinal() + 1) * (h - 70) / 8; }
    private int 标签(boolean 加速) { return x + w - (加速 ? 76 : 143); }
    private boolean 命中(int mx, int my, int ax, int ay, int 宽) {
        return GUI按钮.命中检测(mx, my, ax, ay, 宽, 17);
    }
    private boolean 滑轨(项 项目, int mx, int my) {
        return 命中(mx, my, 左端-5, 行(项目)-8, 右端-左端+10);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        界面外观.主面板(g,x,y,w,h);
        界面外观.详情(g,x+10,y+35,分栏-x-12,h-70);
        界面外观.详情(g,分栏+3,y+35,x+w-14-分栏,h-70);
        g.drawCenteredString(font,title,(x+分栏)/2+4,y+16,亮);
        for (int i=0;i<2;i++) {
            boolean 加速 = i == 1;
            int ax = 标签(加速);
            boolean 选中 = 疾飞 == 加速;
            界面外观.按钮(g,ax,y+12,62,17,命中(mx,my,ax,y+12,62),选中,1);
            GUI按钮.绘制标签(g,font,文本(加速 ? "sprint" : "cruise"),ax,y+12,62,17,选中 ? 亮 : 0xE4D9ED);
        }

        var 玩家 = minecraft.player;
        var 供给 = 玩家.getExistingData(模组附件.飞行动力).orElseGet(飞行供给::读取);
        试样.绘制(g,font,x+16,y+41,分栏-x-24,h-82,供给,方案,疾飞,
                实体动力.质量(玩家),玩家.getGravity());
        Component 提示 = null;
        for (var 项目 : 项.values()) {
            int cy = 行(项目);
            boolean 热 = 拖动 == 项目 || 滑轨(项目,mx,my);
            int 值 = 项目.读取(方案.选取(疾飞));
            g.drawString(font,文本(项目.key),分栏+12,cy-4,热 ? 蓝 : 亮);
            滑块外观.水平(g,左端,右端,cy,(double)值 / 飞行调配.满度,热);
            boolean 悬停 = 命中(mx,my,右端+8,cy-8,17);
            界面外观.按钮(g,右端+8,cy-8,17,17,悬停,false,1);
            图标.归正.绘制(g,右端+16,cy,0,悬停 ? 亮 : 0xFFD6BFDE);
            if (悬停) 提示 = Component.translatable("gui.puellamagi.button.reset");
            if (命中(mx,my,分栏+10,cy-8,左端-分栏-15)) 提示 = 文本(项目.key+".hint");
        }
        int 下 = y+h-29;
        GUI按钮.绘制(g,font,x+14,下,76,17,文本("reset"),mx,my);
        GUI按钮.绘制(g,font,x+w-143,下,62,17,Component.translatable("gui.puellamagi.button.cancel"),mx,my);
        GUI按钮.绘制(g,font,x+w-76,下,62,17,Component.translatable("gui.puellamagi.button.save"),mx,my);
        if (提示 != null && 拖动 == null) g.renderTooltip(font,提示,mx,my);
    }

    private void 修改(项 项目, int 值) {
        方案 = 方案.修改(疾飞, 项目.改为(方案.选取(疾飞),Math.clamp(值,0,飞行调配.满度)));
    }
    private void 跟随(double mx) {
        修改(拖动,(int)Math.round((mx-左端)*飞行调配.满度/(右端-左端)));
    }
    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return false;
        int a=(int)mx,b=(int)my,下=y+h-29;
        if (命中(a,b,标签(false),y+12,62)) 疾飞 = false;
        else if (命中(a,b,标签(true),y+12,62)) 疾飞 = true;
        else if (命中(a,b,x+14,下,76)) 方案 = 方案.修改(疾飞,方式.默认);
        else if (命中(a,b,x+w-143,下,62)) onClose();
        else if (命中(a,b,x+w-76,下,62)) {
            if (!方案.equals(飞行调配.读取(minecraft.player))) 网络工具.发送到服务端(new 飞行调配包(方案));
            onClose();
        } else {
            for (var 项目 : 项.values()) {
                if (命中(a,b,右端+8,行(项目)-8,17)) { 修改(项目,项目.读取(方式.默认)); return true; }
                if (滑轨(项目,a,b)) { 拖动 = 项目; 跟随(mx); return true; }
            }
            return false;
        }
        return true;
    }

    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button != 0 || 拖动 == null) return false;
        跟随(mx);
        return true;
    }

    @Override public boolean mouseReleased(double mx, double my, int button) {
        if (button != 0 || 拖动 == null) return false;
        跟随(mx);
        拖动 = null;
        return true;
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        for (var 项目 : 项.values()) if (滑轨(项目,(int)mx,(int)my)) {
            修改(项目, 项目.读取(方案.选取(疾飞)) + (int)Math.signum(dy)*5);
            return true;
        }
        return false;
    }

    @Override public void onClose() { minecraft.setScreen(上页); }
    @Override public boolean isPauseScreen() { return false; }
}
