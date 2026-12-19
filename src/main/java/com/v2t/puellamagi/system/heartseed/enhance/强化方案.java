package com.v2t.puellamagi.system.heartseed.enhance;

import com.mojang.serialization.Codec;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.development.技能作品集;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.skill.技能条目;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.Optional;

public final class 强化方案 {
    private 强化方案() {}
    private static final 基础技能 技能=基础技能.身体强化;
    public static final 技能作品集<强化分配> 空=new 技能作品集<>(技能.获取ID());
    public static final Codec<技能作品集<强化分配>> 编码=技能作品集.编码(技能.获取ID(),强化分配.编码);

    public static 技能作品集<强化分配> 读取(Player p) {
        return p.getExistingData(模组附件.强化作品记录).orElse(空);
    }
    public static 强化分配 查询(Player p,ResourceLocation id) {
        return 读取(p).查找(id).map(技能作品集.作品::参数).orElse(强化分配.全身);
    }
    public static 强化分配 当前(Player p) {return 查询(p,读取(p).当前());}

    public static void 编辑(ServerPlayer p,ResourceLocation id,String 名称,Optional<强化分配> 参数) {
        if(!技能管理器.获取可用技能(p).contains(技能.获取ID())) return;
        var 旧=读取(p);
        var 新=参数.map(v->旧.保存(id,名称,v)).orElseGet(()->旧.删除(id));
        if(新==旧) {
            p.displayClientMessage(Component.translatable("mana_design.invalid"),true);
            return;
        }
        if(参数.isEmpty()) 技能条目.卸下(p,id);
        p.setData(模组附件.强化作品记录,新);
        if(旧.当前().equals(id) && !id.equals(技能.获取ID())) 技能.刷新强化(p);
    }
}
