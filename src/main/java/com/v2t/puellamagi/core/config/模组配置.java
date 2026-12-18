// 文件路径: src/main/java/com/v2t/puellamagi/core/config/模组配置.java

package com.v2t.puellamagi.core.config;

import com.v2t.puellamagi.魔法少女模组;
import com.v2t.puellamagi.core.config.calamity.天降铁砧配置;
import com.v2t.puellamagi.core.config.calamity.落雷配置;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig.Type;

/**
 * Mod配置统一注册器
 *
 * 配置类型说明：
 * - COMMON: 全局配置，存储在 config/ 目录，所有存档共用
 * - SERVER: 存档配置，存储在 saves/存档/serverconfig/，每个存档独立
 * - CLIENT: 客户端配置，存储在 config/，仅客户端
 */
public class 模组配置 {

    public static void register(ModContainer context) {

        // 使用 COMMON 类型，配置文件在 config/puellamagi/ 目录
        context.registerConfig(Type.COMMON, 时停配置.SPEC, "puellamagi/时停配置.toml");
        context.registerConfig(Type.COMMON, 斩击配置.SPEC, "puellamagi/斩击配置.toml");
        context.registerConfig(Type.COMMON, 心之种配置.SPEC, "puellamagi/心之种配置.toml");
        context.registerConfig(Type.COMMON, 契约配置.SPEC, "puellamagi/契约配置.toml");
        context.registerConfig(Type.COMMON, 灵魂宝石配置.SPEC, "puellamagi/灵魂宝石配置.toml");
        context.registerConfig(Type.COMMON, 假死环境保护配置.SPEC, "puellamagi/假死环境保护配置.toml");
        context.registerConfig(Type.COMMON,搜身配置.SPEC, "puellamagi/搜身配置.toml");
        context.registerConfig(Type.SERVER, 肢体物理配置.SPEC, "puellamagi/肢体物理配置.toml");
        context.registerConfig(Type.COMMON, 通用配置.SPEC, "puellamagi/通用配置.toml");
        context.registerConfig(Type.COMMON, 灾厄配置.SPEC, "puellamagi/灾厄配置.toml");
        context.registerConfig(Type.COMMON, 适应配置.SPEC, "puellamagi/适应配置.toml");
        // 通用资源（魔力值等）：被各能力体系调用的公共资源池数值
        context.registerConfig(Type.COMMON, 通用资源配置.SPEC, "puellamagi/通用资源配置.toml");
        context.registerConfig(Type.COMMON, 力场护盾配置.SPEC, "puellamagi/力场护盾配置.toml");

        // 结界系统：独立包（com.v2t.puellamagi.kekkai）自带配置，
        // 故这里只登记而不把它的字段搬到 core/config 下——搬过来就等于把
        // "结界能独立成模组"这条边界打穿了。
        context.registerConfig(Type.COMMON,
                com.v2t.puellamagi.kekkai.config.结界配置.SPEC, "puellamagi/结界配置.toml");

        // 灾厄·具体事件配置（config/calamity 子包：每个灾厄事件一个独立文件）
        context.registerConfig(Type.COMMON, 天降铁砧配置.SPEC, "puellamagi/calamity/灾厄_天降铁砧.toml");
        context.registerConfig(Type.COMMON, 落雷配置.SPEC, "puellamagi/calamity/灾厄_落雷.toml");

        // 客户端配置（仅本机视觉偏好，不同步）
        context.registerConfig(Type.CLIENT, 客户端配置.SPEC, "puellamagi/客户端配置.toml");

        魔法少女模组.LOGGER.info("配置文件注册完成");
    }
}
