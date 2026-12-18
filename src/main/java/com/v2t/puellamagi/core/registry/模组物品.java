// 文件路径: src/main/java/com/v2t/puellamagi/core/registry/模组物品.java

package com.v2t.puellamagi.core.registry;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.heartseed.心之种物品;
import com.v2t.puellamagi.system.series.impl.心之种系列;
import com.v2t.puellamagi.system.soulgem.item.灵魂宝石物品;
import com.v2t.puellamagi.system.soulgem.item.悲叹之种物品;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import java.util.function.Supplier;

/**
 * 物品注册表
 */
public class 模组物品 {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, 常量.MOD_ID);

    //==================== 灵魂宝石系====================

    public static final Supplier<Item> SOUL_GEM =
            ITEMS.register("soul_gem", 灵魂宝石物品::new);

    public static final Supplier<Item> GRIEF_SEED =
            ITEMS.register("grief_seed", 悲叹之种物品::new);

    public static final Supplier<Item> HEART_SEED =
            ITEMS.register(心之种系列.ID.getPath(), 心之种物品::new);

    // ==================== 注册方法 ====================

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}
