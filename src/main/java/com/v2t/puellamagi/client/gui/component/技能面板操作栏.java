package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.api.实时开关;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.client.input.物理按键同步器;
import com.v2t.puellamagi.client.keybind.按键绑定;
import com.v2t.puellamagi.client.蓄力状态管理;
import com.v2t.puellamagi.core.network.packets.c2s.面板技能请求包;
import com.v2t.puellamagi.system.skill.面板操作;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** 按钮和网格快捷操作都从当前技能生成，状态只读服务端同步结果。 */
public final class 技能面板操作栏 {
    private final int 右, 顶;
    private final java.util.Map<Integer,net.minecraft.resources.ResourceLocation> 按下中 = new java.util.HashMap<>();

    public 技能面板操作栏(int 右,int 顶) { this.右=右; this.顶=顶; }

    public void 松开(int 键) {
        var id = 按下中.remove(键);
        if (id!=null) 网络工具.发送到服务端(new 面板技能请求包(id,面板操作.松开,0));
    }

    public void 释放() { List.copyOf(按下中.keySet()).forEach(this::松开); }

    private static final int 宽 = 32, 高 = 13, 间距 = 3;
    private record 按钮(面板操作 操作, Component 名称, boolean 可用, int 投入, int 上限) {}

    private List<按钮> 按钮组(技能槽位内容 content) {
        var player = Minecraft.getInstance().player;
        var skill = content.获取技能();
        if (skill == null || player == null) return List.of();
        var result = new ArrayList<按钮>(2);
        boolean active = 蓄力状态管理.技能是否开启(player, skill)
                && com.v2t.puellamagi.system.skill.技能条目.当前(player,skill,content.获取ID());
        boolean ready = 玩家能力.是否已变身(player) && !player.isSpectator() && player.isAlive();
        var toggle = active ? 面板操作.关闭 : 面板操作.开启;
        if (toggle.允许(skill, active)) {
            int cd = active ? 0 : 玩家能力.获取技能能力(player).map(c -> c.获取剩余冷却(content.获取ID())).orElse(0);
            var name = cd > 0 ? Component.literal(String.format(java.util.Locale.ROOT, "%.1fs", cd / 20f))
                    : active ? 文案("disable") : skill.面板启动名称();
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
            if (button.上限 > 0) {
                var strip = new 投入条(x, 宽, button.上限);
                int target = hover && button.可用 ? strip.命中(mx) : 0;
                晶片(g, strip, button.投入, target);
                if (target > 0) hint = 文案("select_power", target, button.上限);
                continue;
            }
            GUI按钮.绘制标签(g, font, button.名称, x, 顶, 宽, 高, button.可用 ? 0xFFF2FA : 0x968BA4);
            if (hover && button.可用) {
                hint = modified ? 文案("modified", 按键绑定.技能修饰键.getTranslatedKeyMessage()) : 文案("quick");
            }
        }
        if (hint != null && Minecraft.getInstance().screen != null) Minecraft.getInstance().screen.setTooltipForNextRenderPass(hint);
        return actions.size() * (宽 + 间距);
    }

    /** 每一档占一整格，菱形之间的空隙也可点击。 */
    record 投入条(int 左, int 宽度, int 档数) {
        private static final int 留白 = 2;
        private int 内宽() { return 宽度 - 2 * 留白; }

        int 命中(int mx) {
            if (mx < 左 || mx >= 左 + 宽度) return 0;
            for (int i = 1; i < 档数; i++) {
                if (mx * 2 < 中心(i) + 中心(i + 1)) return i;
            }
            return 档数;
        }

        int 中心(int level) {
            return 左 + 留白 + (2 * level - 1) * 内宽() / (2 * 档数);
        }
    }

    private void 晶片(GuiGraphics g, 投入条 strip, int current, int target) {
        int y = 顶 + 高 / 2;
        int radius = Math.min(2, (strip.内宽() / strip.档数 - 1) / 2);
        for (int level = 1; level <= strip.档数; level++) {
            int cx = strip.中心(level);
            boolean lit = level <= current;
            boolean hover = level == target;
            int top = hover ? 0xFFFFFFFF : lit ? 0xFFFFF2CA : 0xFF786583;
            int base = hover ? 0xFF9FE7FF : lit ? 0xFFE2A357 : 0xFF483955;
            if (hover) g.fill(cx - radius, y + 4, cx + radius + 1, y + 5, base);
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
            int x = 横坐标(i, actions.size());
            if (GUI按钮.命中检测(mx, my, x, 顶, 宽, 高)) {
                var button = actions.get(i);
                if (button.上限 > 0) 发送(0, content, button, new 投入条(x, 宽, button.上限).命中(mx));
                else if (修饰按下()) 快捷操作(content,0);
                else 发送(0, content, button, 0);
                return true;
            }
        }
        return false;
    }

    public void 快捷操作(技能槽位内容 content,int 键) {
        boolean modified = 修饰按下();
        var buttons = 按钮组(content);
        for (var button : buttons) {
            if (button.操作 == 面板操作.修饰 ? modified : !modified || buttons.size() == 1) {
                发送(键, content, button, 0);
                return;
            }
        }
    }

    private static boolean 修饰按下() { return 物理按键同步器.物理是否按下(按键绑定.技能修饰键); }

    private void 发送(int 键, 技能槽位内容 content, 按钮 button, int target) {
        if (!button.可用) return;
        var action = target > 0 ? 面板操作.选择投入 : button.操作;
        if (action==面板操作.开启 && content.获取技能() instanceof 实时开关) 按下中.put(键,content.获取ID());
        网络工具.发送到服务端(new 面板技能请求包(content.获取ID(), action, target));
    }
}
