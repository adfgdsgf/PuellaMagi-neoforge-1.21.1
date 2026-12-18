// 文件路径: src/main/java/com/v2t/puellamagi/魔法少女模组.java

package com.v2t.puellamagi;

import com.mojang.logging.LogUtils;
import com.v2t.puellamagi.core.config.模组配置;
import com.v2t.puellamagi.core.registry.模组实体;
import com.v2t.puellamagi.core.registry.模组物品;
import com.v2t.puellamagi.core.registry.模组音效;
import com.v2t.puellamagi.core.registry.模组菜单类型;
import com.v2t.puellamagi.core.registry.模组世界生成;
import com.v2t.puellamagi.core.registry.模组附件;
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
public class 魔法少女模组 {

    public static final Logger LOGGER = LogUtils.getLogger();

    public 魔法少女模组(IEventBus modEventBus, ModContainer container) {
        模组配置.register(container);
        模组附件.TYPES.register(modEventBus);

        // 注册DeferredRegister
        模组物品.register(modEventBus);
        com.v2t.puellamagi.system.adaptation.content.darkness.随身光源.注册(modEventBus);
        模组音效.register(modEventBus);
        模组菜单类型.register(modEventBus);
        模组实体.register(modEventBus);
        // 区块生成器的 codec。必须在数据包加载之前注册好，否则
        // dimension/kekkai.json 里的 "type": "puellamagi:kekkai" 查不到，
        // 结界维度会整个不存在（见 模组世界生成 的说明）。
        模组世界生成.register(modEventBus);

        LOGGER.info("Puella Magi 模组入口初始化完成");
    }
}
