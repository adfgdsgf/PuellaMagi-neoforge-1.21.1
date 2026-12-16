package com.v2t.puellamagi.client.soulgem;

import com.v2t.puellamagi.api.类型定义.魔法少女类型;
import com.v2t.puellamagi.core.registry.ModItems;
import com.v2t.puellamagi.system.series.impl.灵魂宝石系列;
import com.v2t.puellamagi.system.soulgem.item.灵魂宝石数据;
import com.v2t.puellamagi.system.transformation.魔法少女类型注册表;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/** 模型谓词直接使用固有能力 ID。背包、手持、掉落和仪表都由同一物品模型选择贴图。 */
public final class 灵魂宝石外观 {
    private static final Map<ResourceLocation, ItemStack> 展示样本 = new HashMap<>();

    private 灵魂宝石外观() {}

    public static void 注册模型属性() {
        魔法少女类型注册表.获取系列下所有类型(灵魂宝石系列.ID).stream()
                .map(魔法少女类型::获取固有能力ID).distinct()
                .forEach(id -> ItemProperties.register(ModItems.SOUL_GEM.get(), id,
                        (stack, level, entity, seed) -> id.equals(灵魂宝石数据.获取造型(stack)) ? 1f : 0f));
    }

    public static TextureAtlasSprite 仪表图标(Player player) {
        // 样本只用于客户端解析模型，不进背包。每帧使用当前模型管理器，兼容资源包热重载。
        var ability = 灵魂宝石数据.契约造型(player).orElse(null);
        var sample = 展示样本.computeIfAbsent(ability, id -> {
            var stack = new ItemStack(ModItems.SOUL_GEM.get());
            if (id != null) 灵魂宝石数据.写入造型(stack, id);
            return stack;
        });
        return Minecraft.getInstance().getItemRenderer().getModel(sample, player.level(), player, 0).getParticleIcon();
    }
}
