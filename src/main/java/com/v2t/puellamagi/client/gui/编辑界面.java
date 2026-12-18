package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.foundation.client.ui.自适应界面;
import com.v2t.puellamagi.foundation.client.ui.GUI输入框;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public abstract class 编辑界面 extends 自适应界面 {
    protected 编辑界面(Component title) { this(title,0,0); }
    protected 编辑界面(Component title,int 宽,int 高) { super(title,宽,高); }

    // 原版点击已聚焦控件也会先失焦再聚焦，不能因此开始新的编辑会话。
    @Override public void setFocused(GuiEventListener listener) {
        if (listener instanceof GUI输入框 box && box == getFocused() && box.isFocused()) return;
        super.setFocused(listener);
    }

    protected boolean 结束编辑(int key, int scan, int mods) {
        if (!(getFocused() instanceof GUI输入框 box) || !box.isFocused()) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (!box.keyPressed(key, scan, mods)) return false;
        } else if (key != GLFW.GLFW_KEY_ENTER && key != GLFW.GLFW_KEY_KP_ENTER) {
            return false;
        } else if (!box.内容有效()) return true;
        setFocused(null);
        return true;
    }
}
