package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.api.I能力;
import com.v2t.puellamagi.system.heartseed.weave.丝线技能;
import com.v2t.puellamagi.system.heartseed.weave.环绕技能;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/** 织命类型的契约入口。系列仪表不依赖任何具体技能。 */
public final class 织命能力 implements I能力 {
    public static final ResourceLocation ID = 资源工具.本mod("weave");
    private static final List<I技能> 派生技能 = java.util.stream.Stream.concat(
            基础技能.全部.stream(), java.util.stream.Stream.of(丝线技能.INSTANCE, 环绕技能.INSTANCE)).toList();
    private boolean 激活;

    @Override public ResourceLocation 获取ID() { return ID; }
    @Override public Component 获取名称() { return Component.translatable("girl_type.puellamagi.weave"); }
    @Override public Component 获取描述() { return Component.translatable("girl_type.puellamagi.weave.desc"); }
    @Override public void 激活时(Player player) { 激活 = true; }
    @Override public void 失效时(Player player) { 激活 = false; }
    @Override public boolean 是否激活() { return 激活; }
    @Override public void tick(Player player) {}
    @Override public List<I技能> 获取派生技能() { return 派生技能; }
    @Override public CompoundTag 保存数据() { return new CompoundTag(); }
    @Override public void 加载数据(CompoundTag tag) {}
}
