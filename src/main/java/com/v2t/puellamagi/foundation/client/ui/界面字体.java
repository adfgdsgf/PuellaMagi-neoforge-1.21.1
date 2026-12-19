package com.v2t.puellamagi.foundation.client.ui;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.mixin.access.FontAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.resources.ResourceLocation;

/** 模组界面的默认字形。保留显式指定的图标字体，字库仍由游戏管理和重载。 */
public final class 界面字体 {
    public static final ResourceLocation 字库=资源工具.本mod("ui");
    private static Font 实例;
    private 界面字体() {}

    /** 透视倾斜时使用线性采样。仅属于本字库的图集改变过滤方式。 */
    public static final class 字页 extends FontTexture {
        public 字页(GlyphRenderTypes 类型,boolean 彩色) {super(类型,彩色);}
        @Override public void setFilter(boolean 平滑,boolean 多级) {super.setFilter(true,多级);}
    }

    public static Font 获取() {
        if(实例==null) {
            var 查询=((FontAccessor)Minecraft.getInstance().font).puellamagi$getFonts();
            实例=new Font(id->查询.apply(Minecraft.DEFAULT_FONT.equals(id)?字库:id),false);
        }
        return 实例;
    }
}
