// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/barrier/护盾同步器.java

package com.v2t.puellamagi.system.ability.barrier;

import com.v2t.puellamagi.core.network.packets.s2c.护盾崩解包;
import com.v2t.puellamagi.core.network.packets.s2c.护盾受击包;
import com.v2t.puellamagi.core.network.packets.s2c.护盾状态同步包;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 护盾同步器 —— 把服务端权威的护盾状态推送给需要看见它的客户端
 *
 * <h2>为什么单独一个类，而不是让管理器直接发包</h2>
 * {@link 护盾管理器} 是「状态机 + 纯计算」，不认识网络层；本类是唯一的「状态 → 网络」适配层。
 * 这样两件事互不牵连：改同步策略（频率/范围/字段）不必碰状态逻辑，改状态逻辑不必碰发包。
 * 与项目里 {@code 灾厄标记同步器}、{@code 队伍同步工具} 的分工一致。
 *
 * <h2>发给谁</h2>
 * 护盾是公开可见的（别人开盾你也该看见），故用「追踪该实体的所有客户端 + 他本人」分发：
 * 视野内的玩家自动收到，视野外的玩家不浪费带宽，玩家自己一定收到（要看自己的盾）。
 *
 * <h2>什么时候发</h2>
 * 只在状态<b>真正变化</b>时发，绝不每 tick 无脑刷：
 * <ul>
 *     <li>开/关护盾——状态跃变，必须立刻让所有人看到盾出现/消失。</li>
 *     <li>拦下一次伤害——耐久变了。</li>
 *     <li>耐久回复期间——数值在缓慢连续变化，故按固定间隔补发（见 {@link #散热同步间隔}），
 *         而不是每 tick 发。视觉上过热度只驱动「待机透明度」这种缓变量，
 *         几 tick 的延迟完全看不出来，但带宽差几倍。</li>
 * </ul>
 *
 * <h2>两条通道：状态 vs 事件</h2>
 * 本类有两个发送口，分别对应两类语义不同的数据，<b>不可合并</b>：
 * <ul>
 *     <li>{@link #同步}——发 {@link 护盾状态同步包}，承载<b>连续状态</b>（耐久度）。
 *         它会被反复补发，故只能装幂等的量。</li>
 *     <li>{@link #发受击脉冲}——发 {@link 护盾受击包}，承载一次<b>离散事件</b>。
 *         一次受击发一个，绝不补发。</li>
 * </ul>
 * 曾经受击是状态包里的字段（命中方向 + 命中时刻），结果被补发机制反复重放、
 * 被单槽位互相覆盖，且因为传的是服务端时刻而客户端拿本地时钟去减 → 受击完全不现形。
 * 详见 {@link 护盾受击包} 的类注释。判据是「会被重复发送的包不能装事件」。
 */
public final class 护盾同步器 {

    private 护盾同步器() {}

    /**
     * 散热/自修复期间的补发间隔（tick）。
     *
     * <p>取 5（0.25 秒）：过热度驱动的是待机单元透明度这类缓变视觉量，
     * 4 Hz 的更新率已远超肉眼对「渐隐渐显」的分辨需求；再密就是纯浪费。</p>
     */
    public static final int 散热同步间隔 = 5;

    /**
     * 把某玩家的护盾状态推送给追踪者与他本人。
     *
     * <p>状态为空（从未有过护盾）时发一个「已关闭」包：这不是多余——玩家可能刚从
     * 有盾变成无盾（解除变身/下线重连），必须显式告知客户端清掉缓存里的旧盾。</p>
     *
     * @param player 护盾持有者
     */
    public static void 同步(ServerPlayer player) {
        if (player == null) {
            return;
        }
        护盾数据 数据 = 护盾管理器.获取(player.getUUID());

        护盾状态同步包 包 = (数据 == null)
                ? 构造关闭包(player)
                : 构造状态包(player, 数据);

        网络工具.发送给追踪者和自己(player, 包);
    }

    /**
     * 构造「护盾已关闭」的包（客户端收到后会移除该实体的护盾缓存）。
     */
    private static 护盾状态同步包 构造关闭包(ServerPlayer player) {
        return new 护盾状态同步包(
                player.getId(),
                false,
                1f // 关闭时耐久值不参与渲染，给"完好"以免任何一端误读成濒危
        );
    }

    /**
     * 按当前状态构造同步包。
     *
     * <p>只看"开着没有"：进冷却的同时护盾必然已被关闭（{@code 护盾管理器} 的关闭与崩解
     * 都会重置状态），故开关标志已经涵盖了"冷却中的盾不该渲染"这件事。曾经这里额外
     * 判一次护盾自己的冷却计数器，那个计数器现已删除——冷却的唯一真相是技能冷却表
     * （见 {@code 护盾管理器.是否冷却中}），而渲染压根不需要知道它。</p>
     */
    private static 护盾状态同步包 构造状态包(ServerPlayer player, 护盾数据 数据) {
        if (!数据.是否开启()) {
            return 构造关闭包(player);
        }
        return new 护盾状态同步包(
                player.getId(),
                true,
                数据.获取耐久度()
        );
    }

    /**
     * 推送一次「护盾被打中了」的脉冲事件。
     *
     * <p>与 {@link #同步} 分发口径一致（追踪者 + 本人）：别人的盾被打亮，你也该看见。</p>
     *
     * <p><b>不携带时刻</b>：现形动画的起始时刻由客户端在收包那一刻用自己的 gameTime 打戳。
     * 服务端时刻对客户端不可用——两端时钟各自推进，客户端拿本地时钟去减服务端时刻
     * 可能得到负值，从而把整段动画判为"还没开始"而一帧都不画（本项目实测的
     * 受击不现形即此因）。详见 {@link 护盾受击包} 类注释。</p>
     *
     * @param player   护盾持有者
     * @param 来袭方向 球心 → 命中点的单位向量（由 {@code 护盾管理器.拦截结果} 带出）
     * @param 核心格数 本次光斑该覆盖几格（同样由拦截结果带出，见该记录的字段说明）。
     *                 <p>必须由服务端算：它来自攻击者的碰撞箱，而本包不带攻击者信息，
     *                 客户端无从推断"打过来的东西有多大"。</p>
     */
    public static void 发受击脉冲(ServerPlayer player, Vec3 来袭方向, float 核心格数) {
        if (player == null || 来袭方向 == null) {
            return;
        }
        网络工具.发送给追踪者和自己(player, new 护盾受击包(
                player.getId(),
                (float) 来袭方向.x,
                (float) 来袭方向.y,
                (float) 来袭方向.z,
                核心格数));
    }

    /**
     * 推送一次「护盾被打爆了」的崩解脉冲。
     *
     * <p>与受击脉冲一样是<b>一次性事件</b>、不带时刻、绝不补发（理由同上）。
     * 带落点方向是为了让瓦解从最后那一击处开始扩散，玩家因此看得出是这一发打爆的。</p>
     *
     * <p><b>调用顺序要紧</b>：必须在 {@link #同步} 之前或之后都行，但两者都要发——
     * 崩解时护盾同时失效，状态包会告知客户端"已关闭"，而崩解动画存在客户端的
     * 独立表里，不会被那个关闭连带清掉（见 {@code 客户端护盾缓存.崩解表}）。</p>
     *
     * @param player   护盾持有者
     * @param 落点方向 球心 → 最后一击命中点的单位向量
     */
    public static void 发崩解脉冲(ServerPlayer player, Vec3 落点方向) {
        if (player == null || 落点方向 == null) {
            return;
        }
        网络工具.发送给追踪者和自己(player, new 护盾崩解包(
                player.getId(),
                (float) 落点方向.x,
                (float) 落点方向.y,
                (float) 落点方向.z));
    }
}
