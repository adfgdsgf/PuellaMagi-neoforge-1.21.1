package com.v2t.puellamagi.foundation.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** 原版物品模型和耐久装饰共用同一套缩放，拖拽沿用普通槽位的绘制入口。 */
public record 物品槽位内容(ItemStack 物品) implements I槽位内容 {
    @Override public ResourceLocation 获取ID() { return BuiltInRegistries.ITEM.getKey(物品.getItem()); }
    @Override public Component 获取名称() { return 物品.getHoverName(); }
    @Override public ResourceLocation 获取图标() { return null; }

    @Override public void 绘制(GuiGraphics g, int x, int y, int 边) {
        if (物品.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(边 / 16f, 边 / 16f, 1);
        g.renderItem(物品, 0, 0);
        g.renderItemDecorations(界面字体.获取(), 物品, 0, 0);
        g.pose().popPose();
    }
}
