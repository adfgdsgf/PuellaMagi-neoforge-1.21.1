// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/system/无缝切换标记.java

package com.v2t.puellamagi.kekkai.system;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「这个玩家<b>此刻</b>正在做无缝切换」这一瞬时事实——只为让 Mixin 认得出该拦哪个包。
 *
 * <h2>为什么必须有这么个标记</h2>
 * 无缝切换借用了原版的 {@code ServerPlayer#teleportTo(ServerLevel, ...)} 来搬实体
 * （理由见 {@code 无缝传送服务#搬运玩家}：手工搬要正确处理至少六处状态）。
 * 但那个方法内部会发一个 {@code ClientboundRespawnPacket}，
 * 而客户端收到它就会重建 {@code ClientLevel} 并弹出"正在加载地形"——
 * 正是本系统存在的意义所要消灭的东西。
 *
 * <p>于是有两条路：<b>重写整套搬运流程</b>以避开那个包，或者
 * <b>借用原版流程再精确拦掉那一个包</b>。前者要维护的表面积大得多，
 * 且原版每个小版本都可能往搬运流程里加东西（漏掉就是状态残留）。
 * 故选后者，而"该不该拦"这个判断需要一个跨越调用栈的旗标——就是本类。</p>
 *
 * <h2>为什么是「按玩家」而不是一个全局布尔</h2>
 * 多人同时被卷入同一个结界是常规场景（无限剑制式的领域会把一群人一起拉进去）。
 * 全局布尔会让 A 的切换期间恰好死亡的 B 的重生包也被拦掉，
 * 症状是 B 死后永久卡在黑屏——而这种时序耦合极难复现。
 *
 * <h2>为什么用计数而不是布尔集合</h2>
 * 同一个玩家的切换理论上不该嵌套，但"理论上不该"不等于"不会"：
 * 将来若在切换的某个回调里又触发了一次切换，布尔集合会在内层的
 * {@link #结束} 时提前落下标记，外层剩下的那半段就失去保护。
 * 计数使嵌套天然安全，代价只是一个 int。
 *
 * <h2>生命周期</h2>
 * 由 {@code 无缝传送服务} 在 {@code try/finally} 里成对调用，绝不跨 tick 存活。
 * 若发现标记长期为真，说明有一条路径抛异常且没走 finally——那是 bug，不是状态。
 */
public final class 无缝切换标记 {

    private 无缝切换标记() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 玩家UUID → 嵌套深度。
     *
     * <p>{@code ConcurrentHashMap}：写在服务端主线程，而 Mixin 的读可能发生在
     * 网络线程（包的写出不一定在主线程）。这里不做"读-改-写"的复合操作，
     * {@code merge} 与 {@code computeIfPresent} 已是原子的。</p>
     */
    private static final java.util.Map<UUID, Integer> 深度表 = new ConcurrentHashMap<>();

    /**
     * 进入无缝切换（可嵌套）。
     */
    public static void 开始(UUID 玩家UUID) {
        深度表.merge(玩家UUID, 1, Integer::sum);
    }

    /**
     * 离开无缝切换。归零时移除条目，避免表随玩家数无限增长。
     */
    public static void 结束(UUID 玩家UUID) {
        深度表.computeIfPresent(玩家UUID, (键, 旧值) -> 旧值 <= 1 ? null : 旧值 - 1);
    }

    /**
     * 此人是否正在无缝切换中——{@code KekkaiRespawnSuppressMixin} 的唯一判据。
     */
    public static boolean 是否切换中(UUID 玩家UUID) {
        return 深度表.containsKey(玩家UUID);
    }

    /**
     * 清空。
     *
     * <p>服务器停止时调用：标记本该是瞬时的，但若某次切换因异常漏了 finally，
     * 残留条目会让该玩家<b>永久</b>无法收到正常的重生包（死了就黑屏）。
     * 关服清零至少让重启能自愈。</p>
     */
    public static void 清除全部() {
        深度表.clear();
    }

    /** 玩家下线时清掉他的条目（他的切换已无意义）。 */
    public static void 清除玩家(UUID 玩家UUID) {
        深度表.remove(玩家UUID);
    }
}
