package com.v2t.puellamagi.client.input;

import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.client.keybind.按键绑定;
import com.v2t.puellamagi.client.蓄力状态管理;
import com.v2t.puellamagi.core.network.packets.c2s.技能交互请求包;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.development.可开发技能;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/** 只接管已启用且声明了槽位组合的技能。组合一旦消费，松键不再补发点按。 */
public final class 槽位组合输入 {
    private 槽位组合输入() {}
    private static final Map<Integer, 按住> 当前 = new HashMap<>();

    private static final class 按住 {
        final 可开发技能 技能;
        boolean 已使用;

        按住(可开发技能 skill) { 技能 = skill; }

        boolean 发送(Player p, int slot, 技能交互 action) {
            if (!技能.接收交互(p,action) || !蓄力状态管理.技能是否开启(p,技能)
                    || 蓄力状态管理.获取槽位技能ID(p,slot)
                    .filter(id -> com.v2t.puellamagi.system.skill.技能条目.匹配(p,技能,id)).isEmpty()) return false;
            网络工具.发送到服务端(new 技能交互请求包(技能.获取ID(),action,slot,拖动输入.空));
            已使用 = true;
            return true;
        }
    }

    public static boolean 按下(Player p, int slot) {
        if (当前.containsKey(slot)) return true;
        if (!(蓄力状态管理.获取槽位技能信息(p,slot).orElse(null) instanceof 可开发技能 skill)
                || skill.槽位可关闭() || !蓄力状态管理.槽位技能是否开启(p,slot)) return false;
        当前.put(slot,new 按住(skill));
        return true;
    }

    static boolean 按住中() {
        for (var key : 按键绑定.技能键) if (key.isDown()) return true;
        return false;
    }

    static boolean 组合(Player p, 技能交互 input) {
        var action = switch (input) {
            case 使用 -> 技能交互.槽位使用;
            case 取消 -> 技能交互.槽位取消;
            case 上滚 -> 技能交互.槽位上滚;
            case 下滚 -> 技能交互.槽位下滚;
            default -> null;
        };
        if (action == null) return false;
        for (int i = 0; i < 按键绑定.技能键.length; i++)
            if (按键绑定.技能键[i].isDown() && 按下(p,i) && 当前.get(i).发送(p,i,action)) return true;
        return false;
    }

    public static boolean 松开(Player p, int slot) {
        var held = 当前.remove(slot);
        if (held == null) return false;
        if (!held.已使用) held.发送(p,slot,技能交互.槽位点按);
        return true;
    }

    public static void 取消(int slot) { 当前.remove(slot); }
    public static void 取消() { 当前.clear(); }
}
