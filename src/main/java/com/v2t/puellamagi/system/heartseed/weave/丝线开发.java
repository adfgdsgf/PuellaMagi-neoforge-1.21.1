package com.v2t.puellamagi.system.heartseed.weave;

import com.mojang.serialization.Codec;
import com.v2t.puellamagi.system.development.技能作品集;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.skill.技能条目;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.*;

/** 玩家永久拥有的丝线技能。契约决定能否使用，不拥有也不清理这些记录。 */
public final class 丝线开发 {
    public static final int 名称长度 = 技能条目.名称长度;
    private static ResourceLocation 默认() { return 丝线技能.INSTANCE.获取ID(); }
    public static final Codec<丝线开发> CODEC = 技能作品集.编码(默认(), 丝线参数.CODEC)
            .xmap(丝线开发::new, v -> v.作品集);
    public static final 丝线开发 空 = new 丝线开发(new 技能作品集<>(默认()));
    private final 技能作品集<丝线参数> 作品集;

    private 丝线开发(技能作品集<丝线参数> 作品集) { this.作品集 = 作品集; }
    public static 丝线开发 读取(Player p) {
        return p.getExistingData(模组附件.丝线开发记录).orElse(空);
    }

    public Map<ResourceLocation,String> 名册() { return 作品集.名册(); }
    public Optional<技能作品集.作品<丝线参数>> 查找(ResourceLocation id) { return 作品集.查找(id); }
    public ResourceLocation 当前() { return 作品集.当前(); }
    public 丝线参数 当前参数() { return 查找(当前()).map(技能作品集.作品::参数).orElse(丝线参数.默认); }
    public boolean 可命名(ResourceLocation id,String name) { return 作品集.可命名(id,name); }

    private 丝线开发 更新(技能作品集<丝线参数> 新) { return 新 == 作品集 ? this : new 丝线开发(新); }
    丝线开发 保存(ResourceLocation id,String name,丝线参数 settings) { return 更新(作品集.保存(id,name,settings)); }
    丝线开发 删除(ResourceLocation id) { return 更新(作品集.删除(id)); }
    丝线开发 选用(ResourceLocation id) { return 更新(作品集.选用(id)); }

    public static void 编辑(ServerPlayer p,ResourceLocation id,String name,Optional<丝线参数> data) {
        if (!技能管理器.获取可用技能(p).contains(默认())) return;
        if (data.isPresent() && !丝线预算.读取(p).可保存(data.get())) {
            p.displayClientMessage(Component.translatable("thread.design.range"),true);
            return;
        }
        var old = 读取(p);
        var next = data.map(settings -> old.保存(id,name,settings)).orElseGet(() -> old.删除(id));
        if (next == old) {
            p.displayClientMessage(Component.translatable("thread.design.invalid"),true);
            return;
        }
        if (data.isEmpty()) 技能条目.卸下(p,id);
        p.setData(模组附件.丝线开发记录,next);
    }
}
