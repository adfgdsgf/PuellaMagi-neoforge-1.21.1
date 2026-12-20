package com.v2t.puellamagi.system.heartseed.flow;

import com.mojang.serialization.Codec;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.development.技能作品集;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.skill.技能条目;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

public final class 魔力作品 {
    private 魔力作品() {}
    private static final ResourceLocation 基础=魔力技能.INSTANCE.获取ID();
    public static final 技能作品集<魔力构思> 空=new 技能作品集<>(基础);
    public static final Codec<技能作品集<魔力构思>> 编码=技能作品集.编码(基础,魔力构思.编码);

    public static 技能作品集<魔力构思> 读取(Player p) {
        return p.getExistingData(模组附件.魔力作品记录).orElse(空);
    }

    public static boolean 使用基础(Player p) {return 读取(p).当前().equals(基础);}

    public static 魔力构思 当前(Player p) {
        var 册=读取(p);
        return 册.查找(册.当前()).map(技能作品集.作品::参数).orElse(魔力构思.空白);
    }

    /** 作品已结束，保持在场的仍是基础放置物。不再触发一次作品切换。 */
    static void 回到基础(ServerPlayer 人) {
        var 册=读取(人);
        if(!册.当前().equals(基础)) 人.setData(模组附件.魔力作品记录,册.选用(基础));
    }

    public static void 应用(ServerPlayer p,技能作品集<魔力构思> 旧,技能作品集<魔力构思> 新) {
        p.setData(模组附件.魔力作品记录,新);
        var 技能=魔力技能.INSTANCE;
        if(!技能.是否开启(p) || 旧.当前().equals(新.当前()) && 旧.查找(旧.当前()).equals(新.查找(新.当前()))) return;
        var 会话=com.v2t.puellamagi.system.development.运用入口.会话(p,技能);
        会话.执行(p,操纵规则.切换).ifPresent(msg->{
            p.setData(模组附件.魔力作品记录,旧);
            p.displayClientMessage(msg,true);
        });
    }

    public static void 编辑(ServerPlayer p, ResourceLocation id, String 名称, Optional<魔力构思> 参数) {
        if (!技能管理器.获取可用技能(p).contains(基础) || 参数.filter(v->!v.有效()).isPresent()) return;
        var 旧=读取(p);
        var 新=参数.map(v->旧.保存(id,名称,v)).orElseGet(()->旧.删除(id));
        if (新==旧) {
            p.displayClientMessage(Component.translatable("mana_design.invalid"),true);
            return;
        }
        应用(p,旧,新);
        if(参数.isEmpty() && !读取(p).名册().containsKey(id)) 技能条目.卸下(p,id);
    }
}
