package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.client.input.物理按键同步器;
import com.v2t.puellamagi.client.keybind.按键绑定;
import com.v2t.puellamagi.client.蓄力状态管理;
import com.v2t.puellamagi.core.network.packets.c2s.面板技能请求包;
import com.v2t.puellamagi.system.skill.面板操作;
import com.v2t.puellamagi.util.网络工具;
import com.v2t.puellamagi.util.能力工具;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** 按钮和网格快捷操作都从当前技能生成，状态只读服务端同步结果。 */
public record 技能面板操作栏(int 右, int 顶) {
    private static final int 宽 = 32, 高 = 13, 间距 = 3;
    private record 按钮(面板操作 操作, Component 名称, boolean 可用, int 投入, int 上限) {}

    private List<按钮> 按钮组(技能槽位内容 content) {
        var player = Minecraft.getInstance().player;
        var skill = content.获取技能();
        if (skill == null || player == null) return List.of();
        var result = new ArrayList<按钮>(2);
        boolean active = 蓄力状态管理.技能是否开启(player, skill);
        boolean ready = 能力工具.是否已变身(player) && !player.isSpectator() && player.isAlive();
        var toggle = active ? 面板操作.关闭 : 面板操作.开启;
        if (toggle.允许(skill, active)) {
            int cd = active ? 0 : 能力工具.获取技能能力(player).map(c -> c.获取剩余冷却(content.获取ID())).orElse(0);
            var name = cd > 0 ? Component.literal(String.format(java.util.Locale.ROOT, "%.1fs", cd / 20f))
                    : 文案(active ? "disable" : "enable");
            result.add(new 按钮(toggle, name, ready && cd <= 0, 0, 0));
        }
        if (面板操作.修饰.允许(skill, active)) {
            int level = skill.获取投入档位(player);
            result.add(new 按钮(面板操作.修饰, 文案("modify"), ready, level, skill.获取投入上限()));
        }
        return result;
    }

    private static Component 文案(String key, Object... args) {
        return Component.translatable("gui.puellamagi.skill." + key, args);
    }

    private int 横坐标(int index, int count) { return 右 - (count - index) * (宽 + 间距) + 间距; }

    public int 绘制(GuiGraphics g, Font font, 技能槽位内容 content, int mx, int my) {
        var actions = 按钮组(content);
        Component hint = null;
        for (int i = 0; i < actions.size(); i++) {
            var button = actions.get(i);
            int x = 横坐标(i, actions.size());
            boolean hover = GUI按钮.命中检测(mx, my, x, 顶, 宽, 高);
            boolean modified = button.操作 == 面板操作.修饰;
            boolean highlight = hover || (modified && 修饰按下());
            界面外观.按钮(g, x, 顶, 宽, 高, button.可用 && highlight, false, button.可用 ? 1 : .55f);
            if (button.投入 > 0) 晶片(g, x, button, highlight);
            else GUI按钮.绘制标签(g, font, button.名称, x, 顶, 宽, 高, button.可用 ? 0xFFF2FA : 0x968BA4);
            if (hover && button.可用) {
                hint = modified ? 文案("modified", 按键绑定.技能修饰键.getTranslatedKeyMessage()) : 文案("quick");
            }
        }
        if (hint != null) g.renderTooltip(font, hint, mx, my);
        return actions.size() * (宽 + 间距);
    }

    /** 窄间距下改画短刻度，确保自定义上限时仍能数清每一格。 */
    private void 晶片(GuiGraphics g, int x, 按钮 button, boolean highlight) {
        int count = Math.max(button.投入, button.上限);
        int step = Math.clamp((宽 - 4) / count, 1, 7);
        int left = x + (宽 - (count - 1) * step) / 2;
        int y = 顶 + 高 / 2;
        int radius = Math.min(2, (step - 1) / 2);
        for (int i = 0; i < count; i++) {
            int cx = left + i * step;
            boolean lit = i < button.投入;
            int top = lit ? (highlight ? 0xFFFFFFFF : 0xFFFFF2CA) : 0xFF786583;
            int base = lit ? 0xFFE2A357 : 0xFF483955;
            for (int j = -2; j <= 2; j++) {
                int dx = Math.min(radius, 2 - Math.abs(j));
                g.fill(cx - dx, y + j, cx + dx + 1, y + j + 1, j <= 0 ? top : base);
            }
        }
    }

    public boolean 点击(技能槽位内容 content, int mx, int my) {
        var actions = 按钮组(content);
        if (actions.isEmpty()) return false;
        for (int i = 0; i < actions.size(); i++) {
            if (GUI按钮.命中检测(mx, my, 横坐标(i, actions.size()), 顶, 宽, 高)) {
                if (修饰按下()) 快捷操作(content);
                else 发送(content, actions.get(i));
                return true;
            }
        }
        return false;
    }

    public void 快捷操作(技能槽位内容 content) {
        boolean modified = 修饰按下();
        var buttons = 按钮组(content);
        for (var button : buttons) {
            if (button.操作 == 面板操作.修饰 ? modified : !modified || buttons.size() == 1) {
                发送(content, button);
                return;
            }
        }
    }

    private static boolean 修饰按下() { return 物理按键同步器.物理是否按下(按键绑定.技能修饰键); }

    private static void 发送(技能槽位内容 content, 按钮 button) {
        if (button.可用) 网络工具.发送到服务端(new 面板技能请求包(content.获取ID(), button.操作));
    }
}
