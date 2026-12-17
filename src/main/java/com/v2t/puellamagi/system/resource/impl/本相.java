package com.v2t.puellamagi.system.resource.impl;

import com.v2t.puellamagi.api.resource.I资源类型;
import com.v2t.puellamagi.api.resource.资源极性;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/** 本相不会随魔力回流而复原。 */
public enum 本相 implements I资源类型 {
    INSTANCE;

    public static final ResourceLocation ID = 资源工具.本mod("essence");

    @Override public ResourceLocation 获取ID() { return ID; }
    @Override public Component 获取名称() { return Component.translatable("resource.puellamagi.essence"); }
    @Override public 资源极性 获取极性() { return 资源极性.正向; }
    @Override public float 求上限(Player player) { return 心之种配置.本相耐久.get().floatValue(); }
    @Override public float 获取初始比例() { return 获取极性().获取健康端比例(); }
    @Override public float 获取每秒恢复量(Player player) { return 0; }
    @Override public int 获取恢复延迟tick(Player player) { return 0; }
    @Override public boolean 受创造后门影响() { return false; }
}
