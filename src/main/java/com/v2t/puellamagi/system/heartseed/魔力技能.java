package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.foundation.operation.运用会话;
import com.v2t.puellamagi.system.development.可开发技能;
import com.v2t.puellamagi.system.heartseed.flow.操纵规则;
import java.util.Map;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** 面板与槽位共用同一次世界操纵。技能不持有玩家状态。 */
public enum 魔力技能 implements 可开发技能 {
    INSTANCE;
    private final ResourceLocation id = 资源工具.本mod("mana_flow");

    @Override public ResourceLocation 获取ID() { return id; }
    @Override public Component 获取名称() { return Component.translatable(id.toLanguageKey("skill")); }
    @Override public Component 获取描述() { return Component.translatable(id.toLanguageKey("skill") + ".desc"); }
    @Override public ResourceLocation 获取图标() { return 资源工具.技能图标(id.getPath()); }
    @Override public boolean 可以使用(Player 玩家) {
        return 可开发技能.super.可以使用(玩家) && 试样操纵.读取(玩家)==null;
    }
    @Override public Map<技能交互,技巧> 交互表() {return 操纵规则.交互;}
    @Override public 运用会话<ServerPlayer,?> 创建会话() {return new 运用会话<>(new 操纵规则(id));}
}
