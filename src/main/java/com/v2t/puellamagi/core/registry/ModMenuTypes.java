// 文件路径: src/main/java/com/v2t/puellamagi/core/registry/ModMenuTypes.java

package com.v2t.puellamagi.core.registry;

import com.v2t.puellamagi.system.interaction.menu.搜身菜单;
import com.v2t.puellamagi.常量;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import java.util.function.Supplier;

/**
 * Menu类型注册
 */
public class ModMenuTypes {

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, 常量.MOD_ID);

    public static final Supplier<MenuType<搜身菜单>> 搜身菜单类型 =
            MENUS.register("search", () -> IMenuTypeExtension.create(搜身菜单::createClientMenu));

    public static void register(IEventBus eventBus) {
        MENUS.register(eventBus);
    }
}
