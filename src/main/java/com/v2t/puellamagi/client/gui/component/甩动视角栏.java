package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.api.settings.玩家设置项;
import com.v2t.puellamagi.core.config.客户端配置;
import com.v2t.puellamagi.core.config.客户端配置.甩动视角;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 与个人设置共用同一个枚举值。占用技能槽标题右侧的分隔区，不压缩说明。 */
public record 甩动视角栏(int 左, int 顶, int 宽) {
    private static final 甩动视角[] 选项 = 甩动视角.values();
    private static final int 高 = 13, 间距 = 2;
    private int 格宽() { return (宽 - 间距 * (选项.length - 1)) / (选项.length + 1); }
    private int 起点(甩动视角 mode) { return 左 + 宽 - (格宽() + 间距) * (选项.length - mode.ordinal()) + 间距; }

    甩动视角 命中(int mx, int my) {
        for (var mode : 选项)
            if (GUI按钮.命中检测(mx, my, 起点(mode), 顶, 格宽(), 高)) return mode;
        return null;
    }

    public void 绘制(GuiGraphics g, Font font, int mx, int my) {
        var hover = 命中(mx, my);
        var label = Component.translatable("gui.puellamagi.skill.camera");
        g.drawString(font, label, 起点(选项[0]) - font.width(label) - 5, 顶 + (高 - font.lineHeight) / 2, 0xE3BD97);
        for (var mode : 选项) {
            boolean selected = mode == 客户端配置.甩动镜头.get();
            int x = 起点(mode);
            界面外观.按钮(g, x, 顶, 格宽(), 高, mode == hover, selected, 1);
            var name = Component.translatable(玩家设置项.获取选项翻译键(mode.name()));
            GUI按钮.绘制标签(g, font, name, x, 顶, 格宽(), 高, selected ? 0xFFE1A6 : 0xE4D9ED);
        }
    }

    public boolean 点击(int mx, int my) {
        var choice = 命中(mx, my);
        if (choice == null) return false;
        if (choice != 客户端配置.甩动镜头.get()) {
            客户端配置.甩动镜头.set(choice);
            客户端配置.SPEC.save();
        }
        return true;
    }
}
