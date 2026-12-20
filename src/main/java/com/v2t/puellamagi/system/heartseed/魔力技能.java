package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.api.可定制技能;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.foundation.operation.运用会话;
import com.v2t.puellamagi.core.network.packets.s2c.造物显现包;
import com.v2t.puellamagi.system.development.可开发技能;
import com.v2t.puellamagi.system.development.运用入口;
import com.v2t.puellamagi.system.heartseed.flow.操纵意图;
import com.v2t.puellamagi.system.heartseed.flow.操纵规则;
import com.v2t.puellamagi.system.heartseed.flow.魔力作品;
import com.v2t.puellamagi.system.heartseed.flow.魔力构思;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import java.util.Map;

/** 面板与槽位共用同一次世界操纵。技能不持有玩家状态。 */
public enum 魔力技能 implements 可开发技能, 可定制技能 {
    INSTANCE;
    private final ResourceLocation id = 资源工具.本mod("mana_flow");

    @Override public 造物显现包 远处显现(ServerPlayer 来源,java.util.UUID 编号) {
        var 雾=来源.getExistingData(模组附件.魔力显现).orElse(null);
        var 维度=来源.level().dimension().location();
        return 雾==null ? 造物显现包.撤下(维度,编号)
                : new 造物显现包(维度,编号,魔力底色.读取(来源).值(),雾.位置(),雾,null,null);
    }

    @Override public ResourceLocation 获取ID() { return id; }
    @Override public Component 获取名称() { return Component.translatable(id.toLanguageKey("skill")); }
    @Override public Component 获取描述() { return 魔力构思.基础预设.说明().copy().append("\n").append(Component.translatable("mana_flow.sculpt")); }
    @Override public ResourceLocation 获取图标() { return 资源工具.技能图标(id.getPath()); }
    @Override public boolean 可以使用(Player 玩家) {
        return 可开发技能.super.可以使用(玩家) && 试样操纵.读取(玩家)==null;
    }
    @Override public Map<ResourceLocation,String> 变体(Player p) { return 魔力作品.读取(p).名册(); }
    @Override public ResourceLocation 当前变体(Player p) { return 魔力作品.读取(p).当前(); }
    @Override public void 选用(ServerPlayer p,ResourceLocation 编号) {
        var 旧=魔力作品.读取(p);
        var 新=旧.选用(编号);
        if (旧!=新) p.setData(模组附件.魔力作品记录,新);
    }
    @Override public Component 变体描述(Player p,ResourceLocation 编号, Component 槽位) {
        return 魔力作品.读取(p).查找(编号).map(作品->作品.参数().说明()).orElseGet(this::获取描述);
    }
    @Override public boolean 接收交互(Player p,技能交互 操作) {
        if(p.getExistingData(模组附件.魔力显现).filter(v->v.模式()==操纵意图.方式.临场).isPresent()) return false;
        return 可开发技能.super.接收交互(p,操作) && 魔力作品.当前(p).接收(操作);
    }
    @Override public boolean 备用交互(技能交互 操作) { return 操作==技能交互.使用; }
    @Override public boolean 支持修饰键() { return true; }
    @Override public boolean 支持面板修饰() { return false; }
    @Override public void 修饰键按下时(Player 玩家,Level 世界) {
        if (玩家 instanceof ServerPlayer 人 && 接收交互(人,技能交互.使用))
            运用入口.交互(人,id,技能交互.使用,0,拖动输入.空);
    }
    @Override public Map<技能交互,技巧> 交互表() {return 操纵规则.交互;}
    @Override public 运用会话<ServerPlayer,?> 创建会话() {return new 运用会话<>(new 操纵规则(id));}
}
