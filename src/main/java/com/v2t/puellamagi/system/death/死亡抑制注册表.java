package com.v2t.puellamagi.system.death;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.death.I死亡抑制源;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 死亡抑制源注册表
 *
 * <p>只管"有哪些源"，不管"怎么判、怎么用"——判定聚合与落地拦截归
 * {@link 死亡抑制管理器}。用 {@code LinkedHashMap} 保持注册顺序，
 * 让日志与调试时的遍历顺序稳定（判定本身是"任一为真即抑制"，与顺序无关）。</p>
 */
public final class 死亡抑制注册表 {

    private static final Map<ResourceLocation, I死亡抑制源> 注册表 = new LinkedHashMap<>();

    private 死亡抑制注册表() {}

    public static void 注册(I死亡抑制源 源) {
        if (源 == null) return;

        ResourceLocation id = 源.获取ID();
        if (注册表.containsKey(id)) {
            PuellaMagi.LOGGER.warn("死亡抑制源 {} 已存在，将被覆盖", id);
        }

        注册表.put(id, 源);
        PuellaMagi.LOGGER.debug("注册死亡抑制源: {}", id);
    }

    /**
     * 全部已注册源（只读视图，供聚合判定遍历）
     */
    public static Collection<I死亡抑制源> 全部() {
        return Collections.unmodifiableCollection(注册表.values());
    }

    public static int 获取数量() {
        return 注册表.size();
    }

    /** 仅用于测试 */
    public static void 清空() {
        注册表.clear();
    }
}
