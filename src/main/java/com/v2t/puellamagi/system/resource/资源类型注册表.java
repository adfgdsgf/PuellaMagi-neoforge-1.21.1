// 文件路径: src/main/java/com/v2t/puellamagi/system/resource/资源类型注册表.java

package com.v2t.puellamagi.system.resource;

import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.污浊度资源;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.resource.I资源类型;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 资源类型注册表 —— 全部"可消耗资源"定义的唯一登记处
 *
 * <h2>为什么资源要走注册表</h2>
 * 资源系统的设计目标是「能力体系去调用通用资源」，那么"有哪些资源"就必须是<b>开放集合</b>：
 * 新增一种资源不该牵动资源池、管理器、同步包、HUD 中的任何一处。注册表正是这个开放点——
 * 加一种资源 = 实现 {@link I资源类型} 并在初始化时注册一次，其余基础设施全部复用。
 *
 * <p>与项目内 {@code 技能注册表}/{@code 能力注册表} 的关键区别：那两者注册的是<b>工厂</b>
 * （每次创建新实例，因为技能/能力实例各自持有玩家运行期状态），而资源类型是<b>无状态定义</b>
 * （"魔力值的规则"全局只有一份），故直接注册单例实例，不需要工厂。</p>
 *
 * <p>注册集中在 mod 初始化（单线程），运行期只读，双端共享安全。</p>
 */
public final class 资源类型注册表 {

    private 资源类型注册表() {}

    /**
     * 资源ID → 资源类型定义。
     *
     * <p>用 {@link LinkedHashMap} 而非 HashMap：HUD 要按稳定顺序列出多种资源，
     * 哈希序会让资源条在不同存档/重启后排列不同，观感上像是"位置乱跳"。
     * 保持注册顺序即保持显示顺序，无需额外的排序字段。</p>
     */
    private static final Map<ResourceLocation, I资源类型> 注册表 = new LinkedHashMap<>();

    // ==================== 注册 ====================

    /**
     * 注册一种资源类型。
     *
     * @param 类型 资源定义（无状态单例）
     */
    public static void 注册(I资源类型 类型) {
        if (类型 == null) {
            return;
        }
        ResourceLocation id = 类型.获取ID();
        if (注册表.containsKey(id)) {
            PuellaMagi.LOGGER.warn("资源类型 {} 已存在，将被覆盖", id);
        }
        注册表.put(id, 类型);
        PuellaMagi.LOGGER.debug("注册资源类型: {}", id);
    }

    /**
     * 初始化：注册所有内置资源类型。在 mod 初始化时调用一次。
     */
    public static void 初始化() {
        注册(魔力值.INSTANCE);
        注册(com.v2t.puellamagi.system.resource.impl.本相.INSTANCE);
        注册(出力占用.INSTANCE);
        // 污浊度：逆向资源（攒的是负债），只有灵魂宝石系玩家的池里才会有它的条目。
        // 注册在此而非"灵魂宝石系列初始化"里——注册表登记的是"世上存在这种资源"，
        // 与"谁拥有它"无关；拥有关系由惰性创建决定。
        注册(污浊度资源.INSTANCE);
        PuellaMagi.LOGGER.info("资源类型注册完成，共 {} 种", 注册表.size());
    }

    // ==================== 查询 ====================

    /** 按ID取资源类型定义；未注册返回空 Optional。 */
    public static Optional<I资源类型> 获取(ResourceLocation id) {
        return Optional.ofNullable(注册表.get(id));
    }

    /** 是否已注册。 */
    public static boolean 是否已注册(ResourceLocation id) {
        return 注册表.containsKey(id);
    }

    /** 全部资源类型（只读，按注册顺序）。 */
    public static Collection<I资源类型> 获取全部() {
        return Collections.unmodifiableCollection(注册表.values());
    }

    /** 已注册资源种数。 */
    public static int 获取数量() {
        return 注册表.size();
    }
}
