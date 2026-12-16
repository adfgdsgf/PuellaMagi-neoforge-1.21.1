// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/client/离屏渲染上下文.java
package com.v2t.puellamagi.kekkai.client;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 离屏渲染的线程局部上下文。
 *
 * <p>用于在「主渲染线程上交错进行的多份渲染」之间传递标识——告诉 mixin 们
 * "现在这一次 {@code LevelRenderer#renderLevel} 是在画结界维度，不是主画面"。
 *
 * <p>最直接的用途是在 {@link KekkaiOffscreenSetupRenderMixin} 里：
 * {@code setupRender} 被原版调用时上下文为 null，我们走原版流程；
 * 被离屏渲染调用时上下文有值，我们用同步 BFS 替换原版的异步发现。</p>
 *
 * <p><b>只在渲染线程上使用</b>：离屏渲染与主渲染都在同一个线程（渲染线程）串行执行，
 * 所以不需要同步、也不存在竞态。但如果从别的线程调用这里的方法，行为未定义。</p>
 *
 * <p>调用顺序保证见 {@link 客户端世界池#以离屏渲染}：设置 → 渲染 → 清除，
 * 在同一个 try-finally 块内，且渲染本身不允许失败。</p>
 */
public final class 离屏渲染上下文 {

    /** 当前的相机位置；null 表示"这是主渲染，不是离屏渲染"。 */
    @Nullable
    private static Vec3 相机位 = null;

    /** 私有构造器——这是一个静态工具类，不应被实例化。 */
    private 离屏渲染上下文() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 进入离屏渲染上下文——设置新的相机位，返回旧值以便还原。
     *
     * <p>调用者<b>必须</b>在 finally 块里调用 {@link #退出(Vec3)}，
     * 传入本方法的返回值，否则后续的主渲染会被误判为离屏渲染。</p>
     *
     * <p>支持嵌套：如果当前已在离屏渲染上下文中（嵌套窥视，虽然目前没这场景），
     * 返回的旧值就是外层的相机位，退出时会正确还原。</p>
     *
     * @param 新位置 新的离屏相机位置（世界坐标）
     * @return 进入前的相机位（可能是 null 或外层的位置），必须传给 {@code 退出(...)}
     */
    @Nullable
    public static Vec3 进入(Vec3 新位置) {
        Vec3 旧值 = 相机位;
        相机位 = 新位置;
        return 旧值;
    }

    /**
     * 退出离屏渲染上下文——还原旧的相机位。
     *
     * <p>必须在离屏渲染结束后立即调用（finally 块里），传入 {@code 进入(...)}
     * 的返回值，以恢复到"主渲染"状态或外层离屏上下文。</p>
     *
     * @param 旧位置 {@code 进入(...)} 返回的旧值
     */
    public static void 退出(@Nullable Vec3 旧位置) {
        相机位 = 旧位置;
    }

    /**
     * 获取当前的离屏相机位置。
     *
     * <p>供 mixin 使用：通过 {@code == null} 判断是否走原版流程。</p>
     *
     * @return 如果当前正在进行离屏渲染，返回相机位置；否则返回 null。
     */
    @Nullable
    public static Vec3 获取相机位() {
        return 相机位;
    }
}
