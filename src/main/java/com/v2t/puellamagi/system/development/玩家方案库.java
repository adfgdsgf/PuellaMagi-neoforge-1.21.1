package com.v2t.puellamagi.system.development;

import com.mojang.serialization.Codec;
import com.v2t.puellamagi.system.skill.技能条目;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;

import java.util.Optional;
import java.util.function.Supplier;

/** 保存在玩家附件中的命名方案。编辑只改变记录，已施放的效果由技能决定何时刷新。 */
public final class 玩家方案库<T> {
    private final ResourceLocation 基础;
    private final T 默认;
    private final Supplier<AttachmentType<技能作品集<T>>> 附件;
    public final 技能作品集<T> 空;
    public final Codec<技能作品集<T>> 编码;

    public 玩家方案库(ResourceLocation 基础,T 默认,Codec<T> 编码,Supplier<AttachmentType<技能作品集<T>>> 附件) {
        this.基础=基础;
        this.默认=默认;
        this.附件=附件;
        this.空=new 技能作品集<>(基础);
        this.编码=技能作品集.编码(基础,编码);
    }

    public 技能作品集<T> 读取(Player 人) {
        return 人.getExistingData(附件.get()).orElse(空);
    }
    public T 查询(Player 人,ResourceLocation id) {
        return 读取(人).查找(id).map(技能作品集.作品::参数).orElse(默认);
    }
    public T 当前(Player 人) {return 查询(人,读取(人).当前());}

    public boolean 选用(ServerPlayer 人,ResourceLocation id) {
        var 旧=读取(人);
        var 新=旧.选用(id);
        if(旧==新) return false;
        人.setData(附件.get(),新);
        return true;
    }

    /** 仅当正在使用的方案被修改或删除时，调用方才需要刷新正在运行的技能。 */
    public boolean 编辑(ServerPlayer 人,ResourceLocation id,String 名称,Optional<T> 参数) {
        if(!技能管理器.获取可用技能(人).contains(基础)) return false;
        var 旧=读取(人);
        var 新=参数.map(v->旧.保存(id,名称,v)).orElseGet(()->旧.删除(id));
        if(新==旧) {
            人.displayClientMessage(Component.translatable("mana_design.invalid"),true);
            return false;
        }
        if(参数.isEmpty()) 技能条目.卸下(人,id);
        人.setData(附件.get(),新);
        return 旧.当前().equals(id) && !基础.equals(id);
    }
}
