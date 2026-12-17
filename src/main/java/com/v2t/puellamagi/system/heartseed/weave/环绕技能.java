package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.system.development.可开发技能;
import com.v2t.puellamagi.foundation.operation.运用会话;
import com.v2t.puellamagi.system.development.运用入口;
import com.v2t.puellamagi.system.heartseed.cost.投入选择;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

public enum 环绕技能 implements 可开发技能, 投入选择, com.v2t.puellamagi.api.可选方案 {
    INSTANCE;

    private final ResourceLocation id = 资源工具.本mod("weave_wrap");

    @Override public ResourceLocation 获取ID() { return id; }
    @Override public Component 获取名称() { return Component.translatable(id.toLanguageKey("skill")); }
    @Override public Component 获取描述() {
        return Component.translatable(id.toLanguageKey("skill") + ".desc");
    }
    @Override public String 获取简记() { return Component.translatable(id.toLanguageKey("skill") + ".short").getString(); }
    @Override public ResourceLocation 获取图标() { return 资源工具.技能图标(id.getPath()); }
    @Override public boolean 支持修饰键() { return true; }
    @Override public Optional<Component> 应用投入(ServerPlayer p, int next) {
        return 是否开启(p) ? 运用入口.会话(p, this).调整投入(p, next) : Optional.empty();
    }
    @Override public void 操作反馈(ServerPlayer p,Component message) {
        p.playNotifySound(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_HIT,net.minecraft.sounds.SoundSource.PLAYERS,.7f,.6f);
    }
    @Override public int 方案上限() { return 环绕方案.数量; }
    @Override public int 当前方案(Player player) { return 环绕方案.读取(player).选中(); }
    @Override public java.util.List<Integer> 可用方案(Player player) {
        var drafts = 环绕方案.读取(player).图稿();
        return java.util.stream.IntStream.range(0,drafts.size()).filter(i -> !drafts.get(i).各笔().isEmpty()).boxed().toList();
    }
    @Override public void 切换方案(ServerPlayer p, int index) {
        var saved = 环绕方案.读取(p);
        var error = 运用入口.会话(p,this).执行(p,com.v2t.puellamagi.foundation.operation.技巧.组合(环绕运用.方案名(index)));
        if (error.isPresent()) 操作反馈(p,error.get());
        else new 环绕方案(index,saved.图稿()).保存(p);
    }
    @Override public 运用会话<ServerPlayer, ?> 创建会话() { return new 运用会话<>(new 环绕运用()); }
}
