package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.client.ui.界面外观;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** 两个开发界面共用的回转箭头。保留按钮的键盘操作、旁白和悬停提示。 */
final class 重置按钮 extends Button {
    static final int 尺寸 = 17;

    private 重置按钮(int x, int y, Component 名称, Runnable 操作) {
        super(Button.builder(名称, b -> 操作.run()).bounds(x,y,尺寸,尺寸));
        setTooltip(Tooltip.create(名称));
    }

    static 重置按钮 单项(int x, int cy, Runnable 操作) {
        return new 重置按钮(x,cy-尺寸/2,Component.translatable("gui.puellamagi.button.reset"),操作);
    }

    static 重置按钮 全部(int x, int y, Runnable 操作) {
        return new 重置按钮(x,y,Component.translatable("gui.puellamagi.button.reset_all"),操作);
    }

    @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        boolean 亮起 = active && isHoveredOrFocused();
        界面外观.按钮(g,getX(),getY(),width,height,亮起,false,active ? 1 : .55f);
        画板图元.图标.归正.绘制(g,getX()+width/2,getY()+height/2,0,亮起 ? 画板图元.亮 : 0xFFD6BFDE);
    }
}
