// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/content/入口形态注册表.java

package com.v2t.puellamagi.kekkai.content;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.kekkai.api.I入口形态;
import com.v2t.puellamagi.kekkai.api.entry.内罩盒形态;
import com.v2t.puellamagi.kekkai.api.entry.环绕盒形态;
import com.v2t.puellamagi.kekkai.api.entry.正面门形态;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ID → {@link I入口形态} 的查表。
 *
 * <h2>为什么形态要注册而不是写成枚举</h2>
 * 枚举意味着"所有展开方式都必须在这个文件里"。而需求明确是<b>以后还要加很多种</b>
 * （从中间展开、从头顶罩下、从两侧夹合……），其中一部分可能来自附属模组。
 * 注册表让新增一种形态<b>不必修改任何已有文件</b>——这正是开放封闭原则在此处的实际含义。
 *
 * <h2>为什么用 ConcurrentHashMap</h2>
 * 写在模组初始化（主线程一次），读在<b>服务端 tick 与客户端渲染线程</b>两处。
 * 渲染线程每帧都要按形态 ID 取实例去算面。普通 HashMap 在这种"一写多读、
 * 读者跨线程"的用法下没有可见性保证，而症状是渲染线程偶发读到 null，
 * 表现为窗口闪烁——极难复现也极难归因。
 *
 * <h2>缺失时回落而不抛异常</h2>
 * 形态 ID 来自存档与模板，都可能过期（模组更新删掉了某种形态）。
 * 抛异常会让读档整体失败，把"某种入口方式没了"升级成弃档。
 * 回落到环绕盒则最坏情况是"这个结界的进入方式变了"，人仍进得去，
 * 且日志明确指出是哪个 ID 缺失。
 */
public final class 入口形态注册表 {

    private 入口形态注册表() {
        throw new UnsupportedOperationException("注册表类不可实例化");
    }

    private static final Map<ResourceLocation, I入口形态> 表 = new ConcurrentHashMap<>();

    /** 已警告过的缺失 ID。避免每帧刷屏——渲染线程会反复查同一个缺失 ID。 */
    private static final Map<ResourceLocation, Boolean> 已警告 = new ConcurrentHashMap<>();

    /**
     * 兜底形态。
     *
     * <p>取环绕盒而不是门：它是最初的行为，也是"结界像一块被侵蚀的空间"这个
     * 核心意象的载体。任何回落都应当落在最保守、最不会引起误解的那一种上。</p>
     */
    public static I入口形态 默认形态() {
        return 环绕盒形态.实例;
    }

    public static void 注册(I入口形态 形态) {
        I入口形态 旧 = 表.put(形态.获取ID(), 形态);
        if (旧 != null) {
            PuellaMagi.LOGGER.warn("[结界] 入口形态 {} 被重复注册，后者生效", 形态.获取ID());
        }
    }

    /**
     * 取形态；查不到时回落到默认形态（理由见类注释）。
     *
     * <p>永不返回 {@code null}：调用方分布在 tick 与渲染两条热路径上，
     * 每处都写一遍判空只会漏。</p>
     */
    public static I入口形态 获取或默认(ResourceLocation id) {
        if (id != null) {
            I入口形态 形态 = 表.get(id);
            if (形态 != null) {
                return 形态;
            }
            if (已警告.putIfAbsent(id, Boolean.TRUE) == null) {
                PuellaMagi.LOGGER.error("[结界] 入口形态 {} 未注册，回落为 {}",
                        id, 默认形态().获取ID());
            }
        }
        return 默认形态();
    }

    public static boolean 含有(ResourceLocation id) {
        return id != null && 表.containsKey(id);
    }

    /** 全部已注册 ID（供命令补全与调试输出）。 */
    public static Collection<ResourceLocation> 获取全部ID() {
        return Collections.unmodifiableCollection(表.keySet());
    }

    /**
     * 注册内置三款。
     *
     * <p>这三款覆盖了"观察者站在哪"的三种可能：外面、里面、旁边。
     * 后续新增的形态基本都是这三者的变体（例如"从头顶罩下"是内罩盒
     * 加一条只开顶面的进度曲线），故它们同时也是实现新形态时的参照。</p>
     */
    public static void 注册内置() {
        注册(环绕盒形态.实例);
        注册(内罩盒形态.实例);
        注册(正面门形态.实例);
        PuellaMagi.LOGGER.info("[结界] 已注册 {} 种入口形态", 表.size());
    }
}
