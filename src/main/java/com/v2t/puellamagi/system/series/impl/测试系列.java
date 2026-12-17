// 文件路径: src/main/java/com/v2t/puellamagi/system/series/impl/测试系列.java

package com.v2t.puellamagi.system.series.impl;

import com.v2t.puellamagi.api.series.I系列;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * 测试系列
 *
 * 用于测试能力/技能框架，无特殊机制
 * 不需要灵魂宝石、污浊度等系统
 */
public class 测试系列 implements I系列 {

    public static final ResourceLocation ID = 资源工具.本mod("test_series");
    public static final 测试系列 INSTANCE = new 测试系列();

    private final List<ResourceLocation> 可用类型 = new ArrayList<>();

    private 测试系列() {}

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public Component 获取名称() {
        return Component.literal("测试系列");
    }

    @Override
    public Component 获取描述() {
        return Component.literal("用于测试的系列，无特殊机制");
    }

    @Override
    public ResourceLocation 获取图标() {
        return 资源工具.本mod("textures/gui/series/test.png");
    }

    @Override
    public ResourceLocation 获取核心物品ID() {
        // 测试系列没有核心物品
        return 资源工具.本mod("test_core");
    }

    @Override
    public List<ResourceLocation> 获取可用类型() {
        return 可用类型;
    }

    public void 添加可用类型(ResourceLocation typeId) {
        if (!可用类型.contains(typeId)) {
            可用类型.add(typeId);
        }
    }

    @Override
    public void 加入系列时(Player player) {
        // 测试系列无特殊逻辑
    }

    @Override
    public void 离开系列时(Player player) {
        // 测试系列无特殊逻辑
    }

    @Override
    public void 变身时(Player player) {
        // 测试系列无特殊逻辑
    }

    @Override
    public void 解除变身时(Player player) {
        // 测试系列无特殊逻辑
    }

    @Override
    public void tick(Player player) {
        // 测试系列无tick逻辑
    }
}
