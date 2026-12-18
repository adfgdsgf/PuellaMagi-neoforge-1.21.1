package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.api.settings.玩家设置项;
import com.v2t.puellamagi.core.config.客户端配置;
import com.v2t.puellamagi.core.config.客户端配置.手势视角;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import net.minecraft.client.gui.Font;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 与个人设置共用同一个枚举值。占用技能槽标题右侧的分隔区，不压缩说明。 */
public final class 手势视角栏 {
    private final int 左,顶,宽;
    private final ModConfigSpec.EnumValue<手势视角> 配置;
    private final java.util.List<手势视角> 选项;
    public int 左() { return 左; }

    public 手势视角栏(int x,int y,int width,ModConfigSpec.EnumValue<手势视角> setting) {
        左=x;
        顶=y;
        宽=width;
        配置=setting;
        选项=java.util.Arrays.stream(手势视角.values()).filter(setting.getSpec()::test).toList();
    }
    private static final int 高 = 13, 间距 = 2;
    private int 格宽() { return (宽 - 间距 * (选项.size() - 1)) / (选项.size() + 1); }
    private int 起点(手势视角 mode) { return 左 + 宽 - (格宽() + 间距) * (选项.size() - 选项.indexOf(mode)) + 间距; }

    手势视角 命中(int mx, int my) {
        for (var mode : 选项)
            if (GUI按钮.命中检测(mx, my, 起点(mode), 顶, 格宽(), 高)) return mode;
        return null;
    }

    public void 绘制(GuiGraphics g, Font font, int mx, int my) {
        var hover = 命中(mx, my);
        var label = Component.translatable("gui.puellamagi.skill.camera");
        g.drawString(font, label, 起点(选项.getFirst()) - font.width(label) - 5, 顶 + (高 - font.lineHeight) / 2, 0xE3BD97);
        for (var mode : 选项) {
            boolean selected = mode == 配置.get();
            int x = 起点(mode);
            界面外观.按钮(g, x, 顶, 格宽(), 高, mode == hover, selected, 1);
            var name = Component.translatable(玩家设置项.获取选项翻译键(mode.name()));
            GUI按钮.绘制标签(g, font, name, x, 顶, 格宽(), 高, selected ? 0xFFE1A6 : 0xE4D9ED);
        }
    }

    public boolean 点击(int mx, int my) {
        var choice = 命中(mx, my);
        if (choice == null) return false;
        if (choice != 配置.get()) {
            配置.set(choice);
            客户端配置.SPEC.save();
        }
        return true;
    }
}
