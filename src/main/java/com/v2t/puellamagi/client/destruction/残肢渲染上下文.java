// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残肢渲染上下文.java

package com.v2t.puellamagi.client.destruction;

import net.minecraft.client.model.geom.ModelPart;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * 残肢渲染上下文——"这一帧正在把某个掉落件当成模型来画"的线程级开关（客户端）
 *
 * 为什么需要它（架构性的根修，不是补丁）：
 * 残肢曾由自己手写一套"遍历模型树 + 复刻 initialPose + 自己挑 RenderType + 自己取贴图"的绘制逻辑。
 * 那等于把 MC 的渲染标准重写了一遍，必然漏掉它不知道的东西——羊毛层、村民衣服、盔甲、
 * 发光眼睛这些【覆盖层】各有自己的模型与贴图，手写路径全部丢失；RenderType 也挑错
 * （原版活体用 entityCutoutNoCull，手写用了带背面剔除的 entityCutout → 转个视角就时隐时现）。
 *
 * 正确做法：残肢不自己画，而是【让来源生物的渲染器照原样画一遍】，
 * 由本上下文在 {@code ModelPart.compile} 那一层做两件事：
 * - 属于本掉落件的部件 → 用碎块网格替换原始几何（画出"刀真正切下来的那块"）。
 * - 不属于本掉落件的部件 → 什么都不画。
 * 于是所有覆盖层、贴图、RenderType、光照全部由 MC 自己决定，与活体渲染同一套标准。
 *
 * 与 {@link 残缺渲染上下文} 的分工：那个管"活体身上缺了一块"，本上下文管"掉下来的那块"。
 * 两者互斥——残肢模式下活体上下文必须让路（假实体不该被当成受伤的活体去切）。
 */
public final class 残肢渲染上下文 {
    private 残肢渲染上下文() {}

    /**
     * 一次残肢绘制的上下文。
     *
     * @param 名字映射 部件实例 → 部件名（与几何捕获器存碎块共用的唯一权威映射）
     * @param 碎块     部件名 → 该部件属于本掉落件的碎块网格
     */
    private record 上下文(IdentityHashMap<ModelPart, String> 名字映射,
                          Map<String, List<残缺多边形>> 碎块) {}

    private static final ThreadLocal<上下文> 当前 = new ThreadLocal<>();

    /**
     * 写入闸门：只在"正在输出本掉落件的碎块几何"期间打开。
     *
     * 为什么需要（避免捞进不该捞的东西）：让来源渲染器整体画一遍时，渲染层里还有
     * 手持物品、盔甲蹄、图标等非 ModelPart 的绘制，它们不属于这块残肢。
     * 闸门把"授权写入"这件事显式化——关着的时候顶点缓冲一律丢弃，
     * 而不是靠猜"哪些层该算、哪些不该算"（那才是特殊用例编码）。
     */
    private static final ThreadLocal<Boolean> 开闸中 = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** 打开写入闸门（compile 输出碎块几何前调用，务必配 finally 关闸）。 */
    public static void 开闸() {
        开闸中.set(Boolean.TRUE);
    }

    /** 关闭写入闸门。 */
    public static void 关闸() {
        开闸中.set(Boolean.FALSE);
    }

    /** 闸门是否打开（顶点捕获缓冲源据此决定收不收这个顶点）。 */
    public static boolean 是否开闸() {
        return 开闸中.get();
    }

    /**
     * 进入残肢绘制（调用来源渲染器之前）。
     *
     * @param 名字映射 部件实例 → 部件名
     * @param 碎块     本掉落件的碎块网格（部件名 → 网格）
     */
    public static void 进入(IdentityHashMap<ModelPart, String> 名字映射,
                           Map<String, List<残缺多边形>> 碎块) {
        当前.set(new 上下文(名字映射, 碎块));
    }

    /** 离开残肢绘制（务必放在 finally 里，否则整帧后续渲染都会被误当成残肢）。 */
    public static void 离开() {
        当前.remove();
    }

    /** 当前是否处于残肢绘制中（compile 与活体上下文都据此让路）。 */
    public static boolean 是否残肢模式() {
        return 当前.get() != null;
    }

    /**
     * 反查某部件在本掉落件中的碎块网格。
     *
     * @param 部件 正在 compile 的部件
     * @return 该部件的碎块网格；本部件不属于这个掉落件时返回 null（调用方应【什么都不画】）
     */
    public static List<残缺多边形> 查碎块(ModelPart 部件) {
        上下文 ctx = 当前.get();
        if (ctx == null) {
            return null;
        }
        String 名 = ctx.名字映射.get(部件);
        if (名 == null) {
            return null;
        }
        return ctx.碎块.get(名);
    }
}
