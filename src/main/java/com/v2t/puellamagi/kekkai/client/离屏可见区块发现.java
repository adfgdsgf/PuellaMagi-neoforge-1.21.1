// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/client/离屏可见区块发现.java

package com.v2t.puellamagi.kekkai.client;

import com.v2t.puellamagi.mixin.kekkai.access.KekkaiRenderChunksAccessor;
import com.v2t.puellamagi.mixin.kekkai.access.KekkaiViewAreaAccessor;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * 离屏渲染专用的<b>同步</b>可见区块发现——「窗口里终于有东西」的最后一块。
 *
 * <h2>为什么不能用原版那一套</h2>
 * 1.20.1 的 {@code LevelRenderer#setupRender} 把可见区块发现丢给了
 * {@code Util.backgroundExecutor()}：本帧只是<b>发起</b>任务，结果要之后某帧才落进
 * {@code visibleSections}。对正常渲染毫无问题（相机连续移动，晚一帧无感），
 * 但离屏渲染是在宿主世界那一帧<b>中间</b>同步跑完的：
 * 借用渲染器 → 画一遍 → 立刻还回去，整个过程在一次调用内结束，
 * <b>永远等不到</b>那个异步结果。
 *
 * <p>于是那个列表恒为空，{@code renderSectionLayer} 一个区块都不遍历，
 * 离屏画布上只剩清屏色。这正是诊断数字 {@code C: 0/15000, pC: 000} 的含义：
 * 网格有 15000 格、区块数据有 49 个，而视锥内 0 个、待编译 0 个——
 * 数据与网格都不缺，缺的是"谁来把它们连起来"。</p>
 *
 * <p>沉浸式传送门遇到的是同一件事，它的注释写得很直接：
 * "the vanilla visibility sections discovery code is multi-threaded,
 * when the player teleports through a portal, on the first frame it will not work normally"。
 * 它的对策是在 {@code setupRender} 的 HEAD 直接 {@code ci.cancel()}，
 * 换成自己的同步广度优先遍历。本类就是那个遍历。</p>
 *
 * <h2>为什么是广度优先，而不是「把网格里所有区块都塞进去」</h2>
 * 全塞进去也能出画面，但会把视距立方体内<b>所有</b>区块都提交绘制
 * （15000 格量级），而其中绝大多数被地形挡着或在视锥外。
 * 从摄像机所在区段向外 BFS + 逐个视锥测试，产出的是"确实可能看得见的那些"，
 * 数量通常是几百。这不只是性能考虑：每个区块都要走一次
 * {@code renderSectionLayer} 的顶点上传，数量差两个量级会直接掉帧。
 *
 * <p><b>不做洞穴剔除</b>（原版那套按方块连通性剪枝的 smart cull）：
 * 它依赖异步预计算的可见性图，而那恰恰是我们绕开的东西。
 * 少了它的代价是画一些被墙挡住的区块——正确性不受影响，
 * 因为深度测试仍然会把它们盖掉。</p>
 *
 */
public final class 离屏可见区块发现 {

    private 离屏可见区块发现() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /** BFS 队列与已访问集合复用，避免每帧每结界都新建容器。 */
    private static final ArrayDeque<SectionRenderDispatcher.RenderSection> 待查 = new ArrayDeque<>();
    private static final Set<Long> 已访问 = new HashSet<>();

    /**
     * 上一次 {@link #重算} 里，被选入可见表却<b>还没有编译好网格</b>的区块数。
     *
     * <h3>它用来区分两种"什么都没画出来"</h3>
     * 一帧画不出地形只有两种可能，而两者的修法毫无关系：
     * <ul>
     *   <li><b>可见表是空的</b>：谁都没被选中。那是发现过程本身的问题
     *       （网格没定心、视锥锚点错、渲染器不对）。</li>
     *   <li><b>可见表有内容但都没编译</b>：选中了，可它们还没有顶点数据可画。
     *       那是<b>编译</b>没跟上，与发现过程无关——修法在"何时让它们编译"，
     *       而不是"选中了哪些"。</li>
     * </ul>
     *
     * <p>光看画面这两者完全一样（都是黑的），所以必须让数字自己说。
     * 单独记一个计数而不是在日志里打整张表：表可能有几百项，
     * 而要判断的只是"其中多少还没准备好"。</p>
     */
    private static int 上次未编译数 = 0;

    /** 见 {@link #上次未编译数}。 */
    public static int 取上次未编译数() {
        return 上次未编译数;
    }

    /**
     * 就地重算某个渲染器的可见区块表。
     *
     * <p>调用前提：{@code mc.level} 与该渲染器都已指向目标维度，
     * 且摄像机已被移到 {@code 相机位}（由 {@code 客户端世界池#以离屏渲染} 保证）。</p>
     *
     * @param 渲染器 目标维度<b>专属</b>的渲染器
     * @param 世界   目标维度的世界（用于取高度范围）
     * @param 相机位 摄像机位置（离屏时是平移后的位置，主画面接管时是当前摄像机位）
     * @param 原视锥 调用方手上那个视锥。本方法<b>不改动它</b>，而是自己派生一份
     *               （理由见 {@link #派生视锥}）
     * @return 实际填入的区块数；0 表示这一遍仍然什么都不会画
     */
    public static int 重算(LevelRenderer 渲染器, ClientLevel 世界, Vec3 相机位, Frustum 原视锥) {
        Frustum 视锥 = 派生视锥(原视锥, 相机位);
        KekkaiRenderChunksAccessor 渲染器访问 = (KekkaiRenderChunksAccessor) 渲染器;
        ViewArea 视区 = 渲染器访问.puellamagi$取视区();
        if (视区 == null) {
            return 0;
        }

        ObjectArrayList<SectionRenderDispatcher.RenderSection> 可见表 = 渲染器访问.puellamagi$取可见区块表();
        if (可见表 == null) {
            return 0;
        }

        // ViewArea 按网格尺寸取模定位，需要先把网格摆到当前摄像机附近。
        视区.repositionCamera(相机位.x, 相机位.z);
        KekkaiViewAreaAccessor 视区访问 = (KekkaiViewAreaAccessor) 视区;

        可见表.clear();
        待查.clear();
        已访问.clear();
        上次未编译数 = 0;

        int 视距 = 视区.getViewDistance();

        int 最低段 = SectionPos.blockToSectionCoord(世界.getMinBuildHeight());
        int 最高段 = SectionPos.blockToSectionCoord(世界.getMaxBuildHeight() - 1);

        // 起点：摄像机所在区段。它<b>不做视锥测试</b>——摄像机就在里面，
        // 而视锥对"包含自己的那个盒子"的判定并不可靠（IP 也专门标注了这一点）。
        SectionPos 起点段 = SectionPos.of(BlockPos.containing(相机位));
        int 起Y = Math.max(最低段, Math.min(最高段, 起点段.y()));
        入队(视区访问, 起点段.x(), 起Y, 起点段.z(), true, 视锥, 可见表);

        while (!待查.isEmpty()) {
            SectionRenderDispatcher.RenderSection 当前 = 待查.poll();
            BlockPos 原点 = 当前.getOrigin();
            int cx = SectionPos.blockToSectionCoord(原点.getX());
            int cy = SectionPos.blockToSectionCoord(原点.getY());
            int cz = SectionPos.blockToSectionCoord(原点.getZ());

            if (Math.abs(cx - 起点段.x()) > 视距 || Math.abs(cz - 起点段.z()) > 视距) {
                continue;
            }

            入队(视区访问, cx + 1, cy, cz, false, 视锥, 可见表);
            入队(视区访问, cx - 1, cy, cz, false, 视锥, 可见表);
            入队(视区访问, cx, cy, cz + 1, false, 视锥, 可见表);
            入队(视区访问, cx, cy, cz - 1, false, 视锥, 可见表);
            if (cy + 1 <= 最高段) {
                入队(视区访问, cx, cy + 1, cz, false, 视锥, 可见表);
            }
            if (cy - 1 >= 最低段) {
                入队(视区访问, cx, cy - 1, cz, false, 视锥, 可见表);
            }
        }

        // 区块数据到达时由绑定的渲染器标脏，编译仍由原版按光照就绪情况调度。
        return 可见表.size();
    }

    /**
     * 从调用方那个视锥派生出<b>本次发现专用</b>的一份。
     *
     * <h3>为什么必须拷贝，不能直接用传进来的那个</h3>
     * 下面两步都会<b>就地改写</b>视锥的内部状态（{@code camX/camY/camZ} 与
     * 平面参数）。而传进来的那一份是调用方的：主画面接管时它正是原版
     * 本帧要用来剔除实体与方块实体的那个视锥，改了它会让那一帧的实体
     * 剔除按错误的锚点进行，症状是实体成片闪烁消失。
     *
     * <h3>为什么要 offsetToFullyIncludeCameraCube</h3>
     * 原版的视锥剔除<b>会错误地剔掉摄像机自己所在的那个区段</b>。
     * 沉浸式传送门在 {@code VisibleSectionDiscovery#isVisible} 上方
     * 专门留了一行注释说明这件事：
     *
     * <pre>// NOTE the vanilla frustum culling code may wrongly cull the first section</pre>
     *
     * <p>原因是近裁剪面就在摄像机前方极近处，而摄像机所在区段的包围盒
     * 有一大半在它<b>后面</b>；某些角度下整个盒子都被判在视锥外。
     * 表现是"贴着窗口面时画面正中缺一块"，而退开两步就正常——
     * 极易被误判成窗口面本身的几何问题。</p>
     *
     * <p>{@code offsetToFullyIncludeCameraCube(8)} 的作用是把视锥沿视线
     * <b>向后</b>平移，直到摄像机所在的那个 8 格立方完全落进去。
     * 向后移只会让视锥变得更宽容（多画几个本来看不见的），不会漏画。
     * IP 三处调用点全部传 8，这里照抄。</p>
     *
     * <h3>为什么还要 prepare</h3>
     * 视锥的可见性判定是按"相对摄像机的坐标"做的，而
     * {@code prepare(x, y, z)} 就是告诉它这个锚点在哪。离屏那一遍的摄像机
     * 已被平移到结界维度，若沿用主画面的锚点，判定出的可见区块是
     * "宿主世界那边该看到的那些"，与我们要画的地方相差上万格。
     */
    private static Frustum 派生视锥(Frustum 原视锥, Vec3 相机位) {
        Frustum 视锥 = new Frustum(原视锥).offsetToFullyIncludeCameraCube(8);
        视锥.prepare(相机位.x, 相机位.y, 相机位.z);
        return 视锥;
    }

    /**
     * 取一个区段的渲染块，通过视锥测试则入队并加进可见表。
     *
     * @param 跳过视锥 起点区段用 {@code true}（理由见 {@link #重算}）
     */
    private static void 入队(KekkaiViewAreaAccessor 视区访问,
                             int cx, int cy, int cz,
                             boolean 跳过视锥,
                             Frustum 视锥,
                             ObjectArrayList<SectionRenderDispatcher.RenderSection> 可见表) {
        // 用 SectionPos 打包做去重键：BFS 会从多个方向到达同一区段，
        // 不去重会让同一块被反复入队，队列指数膨胀。
        long 键 = SectionPos.asLong(cx, cy, cz);
        if (!已访问.add(键)) {
            return;
        }

        BlockPos 原点 = SectionPos.of(cx, cy, cz).origin();
        SectionRenderDispatcher.RenderSection 块 = 视区访问.puellamagi$取渲染块(原点);
        if (块 == null || !块.getOrigin().equals(原点)) {
            return;
        }

        if (!跳过视锥 && !视锥.isVisible(块.getBoundingBox())) {
            return;
        }

        可见表.add(块);
        待查.add(块);

        // 统计"选中了但还没有网格"的那些（理由见 上次未编译数）。
        // 用恒等比较而不是 hasNoRenderableLayers()：后者对<b>空气区块</b>
        // 也为真，而空气区块是正常的、没什么可画本来就对——
        // 把它算成"没准备好"会让这个数字永远很大，失去判别力。
        if (块.getCompiled() == SectionRenderDispatcher.CompiledSection.UNCOMPILED) {
            上次未编译数++;
        }
    }

    /** 断开连接时清掉容器，避免持着上一局的渲染块引用。 */
    public static void 清理() {
        待查.clear();
        已访问.clear();
    }
}
