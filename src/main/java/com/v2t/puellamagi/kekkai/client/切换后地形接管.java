// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/client/切换后地形接管.java

package com.v2t.puellamagi.kekkai.client;

import net.minecraft.client.renderer.LevelRenderer;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;

/**
 * 世界切换后的<b>头几帧</b>，让主画面也走同步可见区块发现。
 *
 * <h2>它修的是哪两个症状</h2>
 * <ol>
 *   <li>踏进结界的那一瞬间「闪一下」——像切了一次屏</li>
 *   <li>退出结界后主世界地形<b>整体重载一遍</b>：全部没有模型，下一秒复原</li>
 * </ol>
 *
 * <p>这两个看起来一进一出、毫不相干，其实是<b>同一个根因</b>，
 * 所以由这一个闸门一起解决——{@code 客户端世界池#切换到} 是两条路径唯一的交汇处，
 * 在那里请求接管，进和出就都覆盖到了。</p>
 *
 * <h2>根因</h2>
 * {@code 切换到} 做的是「换指针」：{@code mc.levelRenderer} 从这个维度那份
 * 换成那个维度那份，两边的区块网格都还在，所以<b>不</b>需要重新编译。
 * 但每份渲染器还各有一样<b>不能靠换指针带过来</b>的东西：
 * {@code visibleSections}——「本帧要画哪些区块」的那张表。
 *
 * <p>它由 {@code setupRender} 填，而 1.20.1 的填法是<b>异步</b>的：
 * 本帧只把发现任务丢给 {@code Util.backgroundExecutor()}，结果之后某帧才落地。
 * 于是切换后的第一帧，新渲染器手里那张表还是<b>上一次</b>用它时留下的
 * （刚建好的话就是空的）——那一帧画出来的地形当然不对。等异步结果落地，
 * 画面自己就正常了，这正是「闪一下」与「下一秒复原」的由来。</p>
 *
 * <p>沉浸式传送门在 {@code MyGameRenderer} 里留了同名机制，注释说得很直白：</p>
 * <pre>
 * // the vanilla visibility sections discovery code is multi-threaded
 * // when the player teleports through a portal, on the first frame it will not work normally
 * // so use IP's non-multi-threaded algorithm at the first frame
 * public static int vanillaTerrainSetupOverride = 0;
 * </pre>
 *
 * <h2>为什么复用离屏那套同步发现，而不是另写一份</h2>
 * 缺的东西完全一样：一张「按当前摄像机算出来的、当帧就能用」的可见区块表。
 * {@code 离屏可见区块发现} 就是为此写的，它不关心自己在为谁服务——
 * 传进去的是哪个渲染器、哪个世界、哪个相机位，它就按那三样算。
 * 另写一份的话，两份实现迟早分叉，而分叉的症状是「窗口里和主画面看到的地形不一样」。
 *
 * <h2>为什么要记住是<b>哪一份</b>渲染器</h2>
 * 本系统同时存在多份 {@code LevelRenderer}（每维度一份，见 {@code 客户端世界池}）。
 * 若只记一个帧数而不认渲染器，那么切换后这几帧里<b>任何</b>渲染器进
 * {@code setupRender} 都会被接管——包括结界那一份在同一帧里被离屏渲染调用的情形。
 * 那会让离屏那一遍白算一次（相机位取的是主摄像机而非窗口摄像机），
 * 而且把接管配额提前耗光，真正需要接管的主画面反倒没份。
 *
 * <p>故这里把「切到哪一份」一起记下，只对那一份放行。</p>
 *
 * <h2>为什么用弱引用</h2>
 * 结界收束时 {@code 客户端世界池#丢弃} 会 {@code close()} 掉那份渲染器并从池里移除。
 * 若这里用强引用记着它，那份渲染器（连着它整片区块网格显存的 Java 侧对象）
 * 就会被这个静态字段吊住不放——一处只为「记两帧」而存在的缓存，
 * 却成了整局最大的一份泄漏。弱引用让它该走就走，而接管本来也只关心这两帧内的事。
 *
 * <h2>为什么是「几帧」而不是「一帧」</h2>
 * 一帧在理论上够用：下一帧原版的异步结果就该落地了。但落地时机取决于
 * 后台线程什么时候被调度，卡顿的那一帧完全可能来不及。多接管一帧的代价只是
 * 那一帧少了洞穴剔除（画几个被墙挡住的区块，深度测试会盖掉，不影响正确性），
 * 而少接管一帧的代价是症状原样复现。这个不对称让「宁可多一帧」成为明确的选择。
 */
public final class 切换后地形接管 {

    /**
     * 切换后接管多少帧。
     *
     * <p>2 而不是 1，理由见类注释「为什么是几帧」。</p>
     */
    private static final int 接管帧数 = 2;

    /** 还要接管几帧；0 表示不接管，主画面走原版异步发现。 */
    private static int 剩余帧数 = 0;

    /**
     * 接管哪一份渲染器（弱引用，理由见类注释）。
     *
     * <p>{@code null} 与「引用已被回收」两种情况在
     * {@link #应接管} 里同样处理为不接管。</p>
     */
    @Nullable
    private static WeakReference<LevelRenderer> 目标渲染器 = null;

    private 切换后地形接管() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 请求接管——由 {@code 客户端世界池#切换到} 在换完指针后调用。
     *
     * <p>直接赋值而不是累加：接管是「从现在起的几帧」，
     * 连续两次切换不该让接管时长翻倍。</p>
     *
     * @param 渲染器 切换<b>之后</b>生效的那一份渲染器
     */
    public static void 请求接管(LevelRenderer 渲染器) {
        剩余帧数 = 接管帧数;
        目标渲染器 = new WeakReference<>(渲染器);
    }

    /**
     * 这一帧的这一份渲染器是否该走同步发现；是则<b>顺带消耗一帧配额</b>。
     *
     * <p>判断与消耗合在一处，是为了让调用方无法漏掉消耗——分成两个方法时，
     * 中途因为别的原因提前返回就会把配额永久挂住，症状是主画面从此
     * 一直走同步发现（帧率下降且没人知道为什么）。</p>
     *
     * @param 渲染器 当前进入 {@code setupRender} 的那一份
     */
    public static boolean 应接管(LevelRenderer 渲染器) {
        if (剩余帧数 <= 0) {
            return false;
        }
        LevelRenderer 目标 = 目标渲染器 != null ? 目标渲染器.get() : null;
        if (目标 == null) {
            // 那份渲染器已被丢弃（结界收束）。配额留着没有意义，就地清掉。
            清除();
            return false;
        }
        if (目标 != 渲染器) {
            return false;
        }
        剩余帧数--;
        if (剩余帧数 <= 0) {
            清除();
        }
        return true;
    }

    /** 放掉弱引用与配额。断线清理也可以调，但并非必须（配额只减不增）。 */
    public static void 清除() {
        剩余帧数 = 0;
        目标渲染器 = null;
    }
}
