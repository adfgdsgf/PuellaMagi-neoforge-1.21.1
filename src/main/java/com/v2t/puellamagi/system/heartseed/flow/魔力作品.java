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
        return 册.查找(册.当前()).map(技能作品集.作品::参数).orElse(魔力构思.基础预设);
    }

    public static void 编辑(ServerPlayer p, ResourceLocation id, String 名称, Optional<魔力构思> 参数) {
        if (!技能管理器.获取可用技能(p).contains(基础) || 参数.filter(v->!v.有效()).isPresent()) return;
        var 旧=读取(p);
        var 新=参数.map(v->旧.保存(id,名称,v)).orElseGet(()->旧.删除(id));
        if (新==旧) {
            p.displayClientMessage(Component.translatable("mana_design.invalid"),true);
            return;
        }
        if (参数.isEmpty()) {
            // 删除正在使用的作品时一起结束会话，避免基础预设在下一刻接管输入。
            if (旧.当前().equals(id)) 魔力技能.INSTANCE.关闭时(p,p.level());
            技能条目.卸下(p,id);
        }
        p.setData(模组附件.魔力作品记录,新);
    }
}
