package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.development.可开发技能;
import com.v2t.puellamagi.foundation.operation.运用会话;
import com.v2t.puellamagi.system.development.运用入口;
import com.v2t.puellamagi.system.heartseed.cost.投入选择;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.常量;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.Optional;

public enum 丝线技能 implements 可开发技能, 投入选择 {
    INSTANCE;

    private final ResourceLocation id = 资源工具.本mod("weave");

    @Override public ResourceLocation 获取ID() { return id; }
    @Override public Component 获取名称() { return Component.translatable(id.toLanguageKey("skill")); }
    @Override public Component 获取描述() {
        return Component.translatable(id.toLanguageKey("skill") + ".desc", Component.keybind(常量.技能修饰键标识));
    }
    @Override public String 获取简记() { return Component.translatable(id.toLanguageKey("skill") + ".short").getString(); }
    @Override public ResourceLocation 获取图标() { return 资源工具.技能图标(id.getPath()); }
    @Override public boolean 可拖动(Player p) {
        var state = p.getExistingData(ModCapabilities.丝线显现).map(group -> group.当前()).orElse(null);
        if (state == null || state.线根().isPresent() || state.目标实体() == 0) return false;
        return p.level().getEntity(state.目标实体()) instanceof LivingEntity target
                && target != p && target.isAlive() && !target.isSpectator();
    }
    @Override public boolean 支持修饰键() { return true; }
    @Override public Optional<Component> 应用投入(ServerPlayer p, int next) {
        return 是否开启(p) ? 运用入口.会话(p, this).调整投入(p, next) : Optional.empty();
    }
    @Override public Map<技能交互, 技巧> 交互表() { return 织命运用.交互表; }
    @Override public 运用会话<ServerPlayer, ?> 创建会话() { return 织命运用.创建(); }
}
