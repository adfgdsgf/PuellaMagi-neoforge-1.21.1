// 文件路径: src/main/java/com/v2t/puellamagi/client/pickup/客户端冻结拾取判据.java

package com.v2t.puellamagi.client.pickup;

import com.v2t.puellamagi.api.access.IProjectileAccess;
import com.v2t.puellamagi.api.projectile.I受控投射物;
import com.v2t.puellamagi.api.timestop.时停;
import com.v2t.puellamagi.core.config.时停配置;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * 客户端侧的"这发投射物看起来能捡"判据（决定右击要不要发包）。
 *
 * <h2>为什么客户端要有一份判据，而不是直接发包让服务端判</h2>
 * 右击这个输入是<b>抢占式</b>的：发包的同时要 {@code setCanceled(true)} 吃掉这次点击，
 * 否则会同时触发"用手上的物品对空使用"（吃东西、放方块、拉弓）。
 * 那个取消决定必须<b>当场</b>做出，等不到服务端回话。
 *
 * <p>故这里必须有一份判据。它的语义是"值不值得为此吃掉这次右键"，
 * 而非"这次拾取一定成功"——真正的权威判定在服务端
 * （{@code 冻结投射物注册表} + {@code 冻结投射物拾取}），客户端猜错了只是白发一个包。</p>
 *
 * <h2>判据的三层，从最可靠到最兜底</h2>
 * <ol>
 *   <li><b>受控标记</b>：{@code 受控投射物同步包} 已经把"它被某种能力接管了"这个事实
 *       下发到客户端（那条通道本来就是为了让客户端停止自行模拟而存在的）。
 *       既然事实已经在手边，就直接读它——这是<b>唯一不靠猜</b>的一层。</li>
 *   <li><b>看起来停住了</b>：兜住同步包还没到、或由别的机制冻住的情形。</li>
 *   <li><b>时停专属</b>：读速度倍率与"是否时停内生成"，那是时停者才看得懂的内部状态。</li>
 * </ol>
 *
 * <p>三层是<b>或</b>的关系。判据宽一点没有代价（多发一个几字节的包），
 * 窄了才有代价（右键失灵），故宁可多试。真正的权威判定在服务端。</p>
 *
 * <p>注意<b>不要</b>反过来去同步"哪支箭被谁的力场顶着"这类归属信息：那是服务端
 * 的权威判定所需，客户端只需要回答"值不值得试一次"，为此新开一条状态通道不划算。</p>
 *
 * <h2>与时停的关系</h2>
 * 时停原本有一套自己的客户端判据（读速度倍率与"是否时停内生成"）。
 * 那是"时停者才看得懂"的内部状态，保留；本类在它之外补上
 * <b>与能力无关</b>的通用判据——静止即可试。两者是或的关系。
 */
public final class 客户端冻结拾取判据 {

    private 客户端冻结拾取判据() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * "看起来是停住的"速度阈值（方块/tick 的平方）。
     *
     * <p>用平方避免开方。取一个很小的值：被力场顶住的投射物速度是<b>严格 0</b>
     * （每 tick 被压），而正常飞行的箭至少有零点几。中间地带只有"刚落地插在
     * 方块上的箭"，那种本来就能用原版方式捡，误判也无害。</p>
     */
    private static final double 静止速度平方阈值 = 1.0e-4;

    /**
     * 这发投射物是否值得为它吃掉这次右键。
     *
     * @param 投射物 准星指向的投射物
     * @param 玩家   本机玩家
     */
    public static boolean 值得尝试(Projectile 投射物, Player 玩家) {
        if (投射物 == null || 玩家 == null || 投射物.isRemoved()) {
            return false;
        }

        // 第一层：受控事实已同步到本机，不必猜（覆盖屏障悬停及将来任何接管型能力）
        if (投射物 instanceof I受控投射物 受控 && 受控.puellamagi$是否受控()) {
            return true;
        }

        // 第二层：看起来停住了（兜住同步包尚未抵达的那几 tick）
        if (投射物.getDeltaMovement().lengthSqr() <= 静止速度平方阈值) {
            return true;
        }

        // 时停专属：时停内生成的箭有惯性飞行期，那期间不可捡；其余情形可捡
        return 时停中可捡(投射物, 玩家);
    }

    /**
     * 时停语境下的判据（沿用原有逻辑，见 {@code 时停冻结源} 的服务端对应实现）。
     */
    private static boolean 时停中可捡(Projectile 投射物, Player 玩家) {
        if (!(玩家.level() instanceof 时停 时停)) {
            return false;
        }
        if (!时停.puellamagi$isTimeStopper(玩家) || !时停.puellamagi$hasActiveTimeStop()) {
            return false;
        }
        if (!(投射物 instanceof IProjectileAccess access)) {
            return false;
        }
        return access.puellamagi$getSpeedMultiplier() <= 时停配置.获取静止阈值()
                || !access.puellamagi$isTimeStopCreated();
    }
}
