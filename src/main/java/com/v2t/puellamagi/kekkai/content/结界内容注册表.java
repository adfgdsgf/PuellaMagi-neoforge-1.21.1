// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/content/结界内容注册表.java

package com.v2t.puellamagi.kekkai.content;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.kekkai.api.I结界内容;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ID → {@link I结界内容} 的查表。
 *
 * <h2>为什么用自己的表而不是 Forge 的 DeferredRegister</h2>
 * 内容不是游戏对象（不是方块、物品、实体），没有网络同步、没有数据包覆盖、
 * 不需要按数字 ID 编码。它只被服务端的区块生成读，客户端一无所知。
 * 套一层 Forge 注册表只会引入注册时机的约束，换不来任何东西。
 *
 * <h2>为什么必须是并发容器</h2>
 * 区块生成跑在<b>工作线程</b>上，而查表就发生在那里（见 {@code 结界区块生成器}）。
 * 注册全部发生在启动阶段、读取全部发生在此后，理论上普通 HashMap 也够——
 * 但那依赖「启动写入对工作线程可见」这条没有任何东西保证的假设。
 * {@link ConcurrentHashMap} 让这件事无需推理即成立，代价是查表时一次
 * volatile 读，与后续上万次方块计算相比不值一提。
 *
 * <h2>缺失时的行为</h2>
 * 查不到就回落到 {@link 黑石平原内容}，并且<b>只记一次日志</b>。
 * 理由：查不到发生在区块生成里，每个区块都会撞一次，
 * 原样打日志会在几秒内刷出上万行，把真正的线索淹掉。
 * 而回落到默认内容意味着那一格是平地——人还站得住，比抛异常
 * （区块生成失败 → 客户端永远等不到那块地形）好得多。
 */
public final class 结界内容注册表 {

    private 结界内容注册表() {
        throw new UnsupportedOperationException("注册表类不可实例化");
    }

    private static final Map<ResourceLocation, I结界内容> 表 = new ConcurrentHashMap<>();

    /** 已经为哪些缺失 ID 报过警，避免逐区块刷屏。 */
    private static final Map<ResourceLocation, Boolean> 已警告 = new ConcurrentHashMap<>();

    /**
     * 注册一份内容。
     *
     * <p>重复 ID 直接覆盖并记警告，而不是拒绝：开发期热改内容时覆盖是想要的行为，
     * 而静默拒绝会让人以为改动没生效。</p>
     */
    public static void 注册(I结界内容 内容) {
        I结界内容 旧 = 表.put(内容.获取ID(), 内容);
        if (旧 != null) {
            PuellaMagi.LOGGER.warn("[结界] 内容 {} 被重复注册，后者生效", 内容.获取ID());
        }
    }

    /**
     * 取一份内容；查不到时回落到默认内容（理由见类注释）。
     *
     * <p>永不返回 {@code null}：调用点在区块生成的热路径上，
     * 让它去判空等于把「内容缺失」这件事的处理散布到每个调用者身上。</p>
     */
    public static I结界内容 获取或默认(ResourceLocation id) {
        if (id != null) {
            I结界内容 内容 = 表.get(id);
            if (内容 != null) {
                return 内容;
            }
            if (已警告.putIfAbsent(id, Boolean.TRUE) == null) {
                PuellaMagi.LOGGER.error("[结界] 内容 {} 未注册，该格回落为默认内容", id);
            }
        }
        return 黑石平原内容.实例;
    }

    public static boolean 含有(ResourceLocation id) {
        return id != null && 表.containsKey(id);
    }

    /** 全部已注册 ID（供命令补全与调试输出）。 */
    public static Collection<ResourceLocation> 获取全部ID() {
        return Collections.unmodifiableCollection(表.keySet());
    }

    /**
     * 注册内置内容。
     *
     * <p>集中在一处而不是让各内容类自己在静态块里注册：静态块要靠类被加载才执行，
     * 而「谁会加载它」取决于调用顺序——那是一种时机上的隐式依赖，
     * 表现为「某个内容偶尔不存在」。这里显式列出，加载时机由调用方掌握。</p>
     */
    public static void 注册内置() {
        注册(黑石平原内容.实例);
        注册(试炼场内容.实例);
        PuellaMagi.LOGGER.info("[结界] 已注册 {} 份内容", 表.size());
    }
}
