// 文件路径: src/main/java/com/v2t/puellamagi/util/实体位移跟踪器.java

package com.v2t.puellamagi.util;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「这个实体这一 tick 走了多远」 —— 自己抄快照，不依赖原版字段。
 *
 * <h2>为什么不能用 {@code getDeltaMovement()}</h2>
 * 玩家的移动由<b>客户端上报</b>，服务端把坐标直接写进实体，并不总把位移写回
 * {@code deltaMovement}。那个值对正在走路的玩家常常是零向量，拿它当位移等于这一项不存在。
 *
 * <h2>为什么也不能用 {@code xOld/yOld/zOld}</h2>
 * 那对字段确实是"上一 tick 在哪"，但它<b>由原版在实体 tick 的某个时点刷新</b>。
 * 我们的读取发生在 {@code ServerTickEvent.END}，与那个刷新点的先后关系取决于原版内部
 * 的调用顺序 —— 一旦刷新发生在我们读取之前，差值就是 0，表现为"推不动"，
 * 而且这种失败是<b>静默</b>的：代码看起来完全正确，只是那个数恒为零。
 *
 * <p>本类因此自己持有一份 {@code 上次位置}，并用 {@code gameTime} 保证<b>每 tick 只推进
 * 一次</b>。这样"位移"这个量的口径完全由我们掌握，与原版在哪一步刷新什么无关。
 * 同一 tick 内被调用多次也是幂等的（多发投射物由同一玩家托着时会发生）。</p>
 *
 * <h2>为什么做成通用工具</h2>
 * "力场把东西推开的力度取决于持有者走了多快"这个模式不止屏障悬停要用：任何
 * 「以自身为中心、随身体移动而作用于周围」的能力都需要同一个量。放在 util 层，
 * 各能力共用一份快照，也就不会出现两处各抄一遍、口径还不一致的情况。
 */
public final class 实体位移跟踪器 {

    private 实体位移跟踪器() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 多久没被更新就算过期（tick）。
     *
     * <p>存在的理由是防泄漏：实体可能下线、死亡、跨维度，而本类无从得知。
     * 100 tick（5 秒）足够长到不会误删正在使用中的条目，又足够短到不会攒下垃圾。</p>
     */
    private static final long 过期时长 = 100;

    /** 实体UUID → 位移快照。跨维度全局表。 */
    private static final Map<UUID, 快照> 快照表 = new ConcurrentHashMap<>();

    /**
     * 一个实体的位移快照。
     *
     * <p>可变而非 record：它每 tick 原地推进，用 record 就要每 tick 造一个新对象
     * 塞回 map，对一个每 tick 都跑的东西是无谓的开销。</p>
     */
    private static final class 快照 {
        private Vec3 上次位置;
        private Vec3 位移 = Vec3.ZERO;
        private long 上次时刻;

        private 快照(Vec3 位置, long 时刻) {
            this.上次位置 = 位置;
            this.上次时刻 = 时刻;
        }
    }

    /**
     * 推进这个实体的位移快照（每 tick 调用；同 tick 内重复调用无副作用）。
     *
     * <p>只在服务端记：客户端的位置是插值与预测的结果，据此算出的"位移"没有权威性。</p>
     *
     * <p><b>首次调用只登记基准位置、位移为零</b>。这不是缺陷而是必然：第一次见到它时
     * 没有"上一 tick"可比。表现为能力生效的第一 tick 不推东西，无人可察。</p>
     */
    public static void 更新(LivingEntity 实体) {
        if (实体 == null || 实体.level().isClientSide) {
            return;
        }

        Vec3 当前位置 = 实体.position();
        long 现在 = 实体.level().getGameTime();

        快照 快照 = 快照表.get(实体.getUUID());
        if (快照 == null) {
            快照表.put(实体.getUUID(), new 快照(当前位置, 现在));
            return;
        }

        // 同一 tick 内重复调用直接返回：否则第二次会拿"刚更新过的上次位置"再减一遍，
        // 把位移抹成 0 —— 同一玩家托着两发投射物时就会出现这种自我抵消。
        if (快照.上次时刻 == 现在) {
            return;
        }

        快照.位移 = 当前位置.subtract(快照.上次位置);
        快照.上次位置 = 当前位置;
        快照.上次时刻 = 现在;
    }

    /**
     * 取这个实体最近一 tick 的位移（未跟踪过时为零向量）。
     *
     * @param 实体ID 实体 UUID
     */
    public static Vec3 获取位移(UUID 实体ID) {
        if (实体ID == null) {
            return Vec3.ZERO;
        }
        快照 快照 = 快照表.get(实体ID);
        return (快照 == null) ? Vec3.ZERO : 快照.位移;
    }

    /** 便捷重载：直接问某个实体。 */
    public static Vec3 获取位移(LivingEntity 实体) {
        return (实体 == null) ? Vec3.ZERO : 获取位移(实体.getUUID());
    }

    /** 清掉久未更新的条目（防泄漏，见 {@link #过期时长}）。 */
    public static void 清理过期(long 现在) {
        快照表.entrySet().removeIf(条目 -> 现在 - 条目.getValue().上次时刻 > 过期时长);
    }

    /** 服务器关闭时清空（运行时状态，不持久化）。 */
    public static void 清理全部() {
        快照表.clear();
    }
}
