package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** 面板和技能槽共用工坊。当前只编辑作品，开幕不启动施法或占用出力。 */
public enum 魔力技能 implements I技能 {
    INSTANCE;
    private final ResourceLocation id = 资源工具.本mod("mana_flow");

    @Override public ResourceLocation 获取ID() { return id; }
    @Override public Component 获取名称() { return Component.translatable(id.toLanguageKey("skill")); }
    @Override public Component 获取描述() { return Component.translatable(id.toLanguageKey("skill") + ".desc"); }
    @Override public ResourceLocation 获取图标() { return 资源工具.技能图标(id.getPath()); }
    @Override public 按键类型 获取按键类型() { return 按键类型.瞬发; }
    @Override public int 获取冷却时间() { return 0; }
    @Override public boolean 回放重演时跳过执行() { return true; }
    @Override public boolean 可以使用(Player 玩家) { return 试样操纵.读取(玩家) == null; }

    @Override public void 执行(Player 玩家, Level 世界) {
        if (玩家 instanceof ServerPlayer 人) 试样操纵.开幕(人);
    }
}
