// 文件路径: src/main/java/com/v2t/puellamagi/PuellaMagi.java

package com.v2t.puellamagi;

import com.mojang.logging.LogUtils;
import com.v2t.puellamagi.core.config.ModConfig;
import com.v2t.puellamagi.core.registry.ModEntities;
import com.v2t.puellamagi.core.registry.ModItems;
import com.v2t.puellamagi.core.registry.ModSounds;
import com.v2t.puellamagi.core.registry.ModMenuTypes;
import com.v2t.puellamagi.core.registry.ModWorldGen;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import org.slf4j.Logger;

/**
 * Puella Magi 模组主类
 *
 * 职责：模组入口，注册EventBus和Config
 * 所有初始化逻辑在模组事件.java中处理
 */
@Mod(常量.MOD_ID)
public class PuellaMagi {

    public static final Logger LOGGER = LogUtils.getLogger();

    public PuellaMagi(IEventBus modEventBus, ModContainer container) {
        ModConfig.register(container);
        ModCapabilities.TYPES.register(modEventBus);

        // 注册DeferredRegister
        ModItems.register(modEventBus);
        com.v2t.puellamagi.system.adaptation.content.darkness.随身光源.注册(modEventBus);
        ModSounds.register(modEventBus);
        ModMenuTypes.register(modEventBus);
        ModEntities.register(modEventBus);
        // 区块生成器的 codec。必须在数据包加载之前注册好，否则
        // dimension/kekkai.json 里的 "type": "puellamagi:kekkai" 查不到，
        // 结界维度会整个不存在（见 ModWorldGen 的说明）。
        ModWorldGen.register(modEventBus);

        LOGGER.info("Puella Magi 模组入口初始化完成");
    }
}
