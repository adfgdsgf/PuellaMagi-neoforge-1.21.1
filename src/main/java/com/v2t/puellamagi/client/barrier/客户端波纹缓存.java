// 文件路径: src/main/java/com/v2t/puellamagi/client/barrier/客户端波纹缓存.java

package com.v2t.puellamagi.client.barrier;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 客户端波纹缓存 —— 存放"屏障某处荡开了一圈波纹"这类离散事件（纯客户端运行时数据）。
 *
 * <h2>为什么不复用 {@code 客户端护盾缓存} 的受击表</h2>
 * 受击表里的每一项都<b>依附于某面护盾</b>：它记的是球面方向（单位向量），
 * 由护盾渲染器换算成"点亮哪几个蜂巢单元"。波纹不是这样的东西——
 * 它是画在<b>世界坐标某一点</b>上的独立环形，位置与朝向都由拦截点决定，
 * 与护盾的蜂巢网格无关，甚至可以在护盾已经关闭之后仍然荡完。
 *
 * <p>硬把它塞进受击表，就得让那张表同时表达"球面方向"和"世界坐标"两种语义，
 * 渲染侧再按某个标志位分岔——这正是要避免的"两套东西合成一张表"。</p>
 *
 * <h2>时间不变式：只有客户端一个时钟</h2>
 * 每条记录的 {@code 起始时刻} 一律是<b>客户端本地</b> gameTime，在收包处打戳
 * （见 {@code 屏障波纹包.handle}），绝不接受服务端下发的时刻。理由与护盾受击
 * 完全相同：两端时钟各自推进，用服务端时刻去减本地时钟可能得到负值，
 * 整段动画会被判成"还没开始"而一帧都不画（本项目已在护盾受击上踩过一次）。
 *
 * <h2>为什么是列表而不是 Map</h2>
 * 波纹没有"归属者"这种键——同一点可以连续荡开好几圈（悬停期间每隔一段时间重播），
 * 它们各自独立扩散、各自淡出，不存在互相覆盖的语义。列表 + 到期回收即可。
 *
 * <p>不持久化；断开连接时由 {@link #清除全部} 清空。</p>
 */
public final class 客户端波纹缓存 {

    private 客户端波纹缓存() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 同时存在的波纹上限。
     *
     * <p>每圈波纹每帧要生成一圈顶点（分段数 × 2 个三角带顶点），实例数直接乘进
     * 每帧的顶点量。超上限时挤掉<b>最旧</b>的：它已经扩散到最大、淡到最透明，
     * 视觉损失最小。</p>
     *
     * <p>取 24：默认单圈约 20 tick，24 个实例意味着一秒内荡开 24 圈仍能全画，
     * 远超"看得出是几圈"的辨识上限。</p>
     */
    private static final int 最大波纹数 = 24;

    /**
     * 一圈波纹。
     *
     * @param 中心     世界坐标（拦截点/悬停点）
     * @param 法向     环所在平面的法线（单位向量，= 球心 → 中心的方向）。
     *                 <p>波纹要"贴在屏障表面上"荡开，即环平面与球面相切，
     *                 故法向取球面法向。若给个固定方向（例如始终朝上），
     *                 从侧面挡下的箭会看到一圈躺在水平面上的环，与盾面完全脱开。</p>
     * @param 起始时刻 <b>客户端本地</b> gameTime（收包时打戳，见类注释）
     * @param 时长     本圈从荡开到消失的 tick 数
     * @param 最大半径 扩散到最大时的半径（方块）
     * @param 强度     整体浓度倍率（0~1），由触发场合决定：反弹/销毁较强，悬停维持较淡
     */
    public record 波纹(Vec3 中心, Vec3 法向, long 起始时刻, int 时长,
                       float 最大半径, float 强度) {

        /** 已过完生命周期（可回收）。 */
        public boolean 已结束(long 当前时刻) {
            return 当前时刻 - 起始时刻 >= 时长;
        }

        /**
         * 本圈的进度 0~1（含帧内插值，故是浮点 tick）。
         *
         * <p>带 partialTick 而不是整 tick：波纹扩散得快（约一秒内走完），
         * 只按整 tick 求进度会让它以 20Hz 一跳一跳地放大，肉眼可见台阶。</p>
         */
        public float 求进度(long 当前时刻, float partialTick) {
            float 已过 = (当前时刻 - 起始时刻) + partialTick;
            float t = 已过 / Math.max(1, 时长);
            return Math.max(0f, Math.min(1f, t));
        }
    }

    /**
     * 活跃波纹表。
     *
     * <p>用 {@link CopyOnWriteArrayList}：写入来自网络线程的 enqueueWork（客户端主线程），
     * 读取来自渲染。两者虽同在主线程，但渲染遍历期间若发生写入（同一帧内收到新包）
     * 普通列表会抛并发修改异常。波纹数量小、写入低频，复制的代价可忽略。</p>
     */
    private static final List<波纹> 波纹表 = new CopyOnWriteArrayList<>();

    // ==================== 写入（网络调用） ====================

    /**
     * 追加一圈波纹。
     *
     * <p>顺手回收已结束的实例：这里是唯一会让实例增多的入口，在此清理，
     * 表长就不会随游玩时间无界增长，渲染器也无需承担清理职责
     * （渲染只读，让它改状态会引入"看着才会清"的隐性依赖）。</p>
     *
     * @param 当前时刻 客户端本地 gameTime
     */
    public static void 加入(Vec3 中心, Vec3 法向, long 当前时刻,
                            int 时长, float 最大半径, float 强度) {
        if (中心 == null || 法向 == null || 法向.lengthSqr() < 1.0e-12) {
            return; // 退化输入：没有可画的平面
        }

        波纹表.removeIf(圈 -> 圈.已结束(当前时刻));

        波纹表.add(new 波纹(中心, 法向.normalize(), 当前时刻,
                Math.max(1, 时长), Math.max(0.01f, 最大半径), 强度));

        while (波纹表.size() > 最大波纹数) {
            波纹表.remove(0);
        }
    }

    // ==================== 读取（渲染调用） ====================

    /** 渲染器的快速退出判据。 */
    public static boolean 是否有波纹() {
        return !波纹表.isEmpty();
    }

    /**
     * 取当前仍在播放的波纹（已剔除到期项）。
     *
     * <p>返回快照而非活表：渲染遍历期间不受写入影响，也避免把内部容器暴露出去。</p>
     */
    public static List<波纹> 获取活跃(long 当前时刻) {
        if (波纹表.isEmpty()) {
            return Collections.emptyList();
        }
        List<波纹> 结果 = new ArrayList<>(波纹表.size());
        for (波纹 圈 : 波纹表) {
            if (!圈.已结束(当前时刻)) {
                结果.add(圈);
            }
        }
        return 结果;
    }

    // ==================== 生命周期 ====================

    /** 断开连接时清空，防止换服残留上一局的波纹。 */
    public static void 清除全部() {
        波纹表.clear();
    }
}
