package com.v2t.puellamagi.system.resource.impl;

import com.v2t.puellamagi.api.resource.I资源类型;
import com.v2t.puellamagi.api.resource.资源极性;
import com.v2t.puellamagi.core.config.通用资源配置;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.resource.资源管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/** 逆向额度。当前值表示已占用的出力，开启增加，关闭归还，不随时间回流。 */
public enum 出力占用 implements I资源类型 {
    INSTANCE;

    public static final ResourceLocation ID = 资源工具.本mod("output_load");

    @Override public ResourceLocation 获取ID() { return ID; }
    @Override public Component 获取名称() { return Component.translatable("resource.puellamagi.output_load"); }
    @Override public 资源极性 获取极性() { return 资源极性.逆向; }
    @Override public float 求上限(Player player) {
        float ratio = 资源管理器.是否拥有资源(player, 本相.ID) ? 资源管理器.获取百分比(player, 本相.ID) : 1;
        return 通用资源配置.出力上限.get().floatValue() * ratio;
    }
    @Override public float 获取初始比例() { return 获取极性().获取健康端比例(); }
    @Override public float 获取每秒恢复量(Player player) { return 0; }
    @Override public int 获取恢复延迟tick(Player player) { return 0; }
    @Override public boolean 受创造后门影响() { return false; }
}
