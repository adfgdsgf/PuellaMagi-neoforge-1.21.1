// 文件路径: src/main/java/com/v2t/puellamagi/system/projectile/受控投射物服务.java

package com.v2t.puellamagi.system.projectile;

import com.v2t.puellamagi.api.projectile.I受控投射物;
import com.v2t.puellamagi.core.network.packets.s2c.受控投射物同步包;
import com.v2t.puellamagi.foundation.physics.动量偏转;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 受控投射物服务 —— 「让一发投射物真的停下来」的唯一实现。
 *
 * <h2>为什么要有这么一层，而不是各能力各写一套</h2>
 * "把投射物停在半空"是多个能力共同需要的原语：屏障悬停要它停在盾面上，
 * 时停要它停在时间里，将来的压力场要它停在场里。三者的差别<b>只在
 * "停在哪、什么时候放"</b>；而"怎么让它真的停下来"完全一样，且这件事
 * 意外地有四个独立的坑，每一个都足以让观感崩掉：
 * <ol>
 *   <li><b>它自己会动</b>：位移写在各投射物子类的 {@code tick()} 里。不接管 tick
 *       而只在事后把位置改回去，就是"先飞一段、再被拽回"——每 tick 都在发生，
 *       且两者的先后随事件注册顺序浮动，于是症状<b>非确定性</b>
 *       （"站着不动也会被弹走，偶尔又能停住"）。</li>
 *   <li><b>火球不看速度</b>：{@link AbstractHurtingProjectile} 靠
 *       {@code accelerationPower} 每 tick 自行加速。只清 {@code deltaMovement}
 *       它下一 tick 又动起来了。</li>
 *   <li><b>客户端一无所知</b>：它会照常自行模拟。<b>服务端修得再对也没用</b>，
 *       画面上仍是飞出去→被拉回。必须把"受控"这个事实同步过去，
 *       让两端在<b>同一个判据</b>上各自停住。</li>
 *   <li><b>朝向会自己回正</b>：服务端不再更新朝向，客户端却仍在插值，
 *       投射物会在原地缓慢摆动，看起来像在挣扎。必须每 tick 把锁定朝向写回。</li>
 * </ol>
 *
 * <p>四个坑与"哪个能力在用"毫无关系。收敛到这一处，每种能力只需要回答
 * 它自己那两个问题（停在哪、什么时候放），而不必各自再踩一遍。</p>
 *
 * <h2>职责边界：本类不决定"停在哪"</h2>
 * 本类只维持<b>受控不变量</b>：速度为零、自主动力为零、朝向锁定、两端同步。
 * 位置由调用方每 tick 自行摆放（屏障悬停摆在球面上，时停就地不动）。
 * 这条边界让本类不必认识任何能力，也不必知道"球面""压力场"是什么。
 *
 * <h2>谁先接管，谁负责释放</h2>
 * {@link #接管} 对已受控的投射物直接返回 {@code false} 而<b>不</b>抢占：
 * 若允许抢占，捕获快照就会被后来者用"受控期间的零速度"覆盖掉，
 * 释放时便丢了它原本的去向，投射物会原地垂直坠落。
 */
public final class 受控投射物服务 {

    private 受控投射物服务() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 受控状态向客户端重播的间隔（tick）。
     *
     * <p>为什么必须重播：受控是<b>状态</b>而非事件。中途才进入视野的玩家
     * （新登录、跨区块、重连）收不到接管那一刻的包，会看到一支自行乱飞的箭。
     * 包内容幂等，重复收到无副作用。</p>
     */
    private static final int 受控重播间隔 = 20;

    // ==================== 查询 ====================

    /** 取受控访问接口；由 Mixin 注入到 {@code Projectile}，故对任何投射物都成立。 */
    private static I受控投射物 访问(Projectile 投射物) {
        return (投射物 instanceof I受控投射物 状态) ? 状态 : null;
    }

    /** 此刻是否被某种能力接管。 */
    public static boolean 是否受控(Projectile 投射物) {
        I受控投射物 状态 = 访问(投射物);
        return 状态 != null && 状态.puellamagi$是否受控();
    }

    /**
     * 是否正被<b>指定来源</b>接管。
     *
     * <p>供能力判断"这发是我管着的吗"：拾取归属、释放时机等都需要它，
     * 否则 A 能力会去释放 B 能力托着的投射物。</p>
     */
    public static boolean 是否受控于(Projectile 投射物, String 控制源) {
        I受控投射物 状态 = 访问(投射物);
        return 状态 != null
                && 状态.puellamagi$是否受控()
                && 控制源 != null
                && 控制源.equals(状态.puellamagi$获取控制源());
    }

    /** 接管者 UUID（未受控时为 {@code null}）。 */
    public static UUID 获取控制者(Projectile 投射物) {
        I受控投射物 状态 = 访问(投射物);
        return (状态 == null || !状态.puellamagi$是否受控()) ? null : 状态.puellamagi$获取控制者();
    }

    /** 受控期间"它此刻朝哪"（未受控或未设置时为 {@code null}）。 */
    public static Vec3 获取当前方向(Projectile 投射物) {
        I受控投射物 状态 = 访问(投射物);
        return (状态 == null) ? null : 状态.puellamagi$获取当前方向();
    }

    /**
     * 接管那一刻的速度（未受控或未设置时为 {@code null}）。
     *
     * <p>开放这个查询是因为"该还它多少速度"是<b>能力</b>的判断：屏障要剔除朝内的分量、
     * 时停可能原样还回。调用方需要先看到原值，才能算出自己想要的释放速度，
     * 再交给 {@link #按速度释放}。本层不替它们决定。</p>
     */
    public static Vec3 获取捕获速度(Projectile 投射物) {
        I受控投射物 状态 = 访问(投射物);
        return (状态 == null) ? null : 状态.puellamagi$获取捕获速度();
    }

    /** 接管前是否本就免疫重力（供调用方判断"剩 0 速度时该不该给它一点推力"）。 */
    public static boolean 获取原本无重力(Projectile 投射物) {
        I受控投射物 状态 = 访问(投射物);
        return 状态 != null && 状态.puellamagi$获取原本无重力();
    }

    // ==================== 接管 ====================

    /**
     * 接管一发投射物：抄下原始物理状态、清零一切自主运动、锁定朝向、通知客户端。
     *
     * @param 投射物 目标
     * @param 控制者 接管者（通常是开启能力的玩家）
     * @param 控制源 来源标签（如 {@code "barrier_hover"}），用于归属判定
     * @return 是否是本次新接管（{@code false} = 之前就被接管着，快照未被改写）
     */
    public static boolean 接管(Projectile 投射物, LivingEntity 控制者, String 控制源) {
        I受控投射物 状态 = 访问(投射物);
        if (状态 == null) {
            return false;
        }
        if (状态.puellamagi$是否受控()) {
            return false;
        }

        // 快照必须在压速度<b>之前</b>抄：压完再抄只能抄到 0，
        // 释放时便无从知道"它原本要去哪、有多快"。
        Vec3 捕获速度 = 投射物.getDeltaMovement();
        状态.puellamagi$设置捕获速度(捕获速度);
        状态.puellamagi$设置原本无重力(投射物.isNoGravity());
        if (投射物 instanceof AbstractHurtingProjectile 火球) {
            状态.puellamagi$设置捕获动力(火球.accelerationPower);
        } else {
            状态.puellamagi$设置捕获动力(0);
        }

        状态.puellamagi$设置当前方向(求初始方向(投射物, 捕获速度));
        状态.puellamagi$设置控制者(控制者 == null ? null : 控制者.getUUID());
        状态.puellamagi$设置控制源(控制源);
        状态.puellamagi$设置受控(true);

        写回锁定朝向(投射物, 状态, 状态.puellamagi$获取当前方向());
        压住运动(投射物);
        广播受控(投射物, true);
        return true;
    }

    /**
     * 求接管那一刻的"朝向"。
     *
     * <p>优先用速度方向；速度已经是 0（例如上一 tick 刚被别的东西停住）时退回
     * 模型朝向。两者都退化时给正上方——它只是个不会让后续数学炸掉的占位，
     * 而非有意义的物理方向。</p>
     */
    private static Vec3 求初始方向(Projectile 投射物, Vec3 捕获速度) {
        if (捕获速度 != null && 捕获速度.lengthSqr() > 1.0e-8) {
            return 捕获速度.normalize();
        }
        Vec3 视线 = 投射物.getLookAngle();
        return (视线.lengthSqr() > 1.0e-8) ? 视线.normalize() : new Vec3(0, 1, 0);
    }

    // ==================== 每 tick 维持 ====================

    /**
     * 维持受控不变量，并<b>告知调用方是否应当跳过原版 tick</b>。
     *
     * <p>由各投射物子类的 tick 注入点在 HEAD 处调用：返回 {@code true} 即
     * {@code ci.cancel()}。两端都调用它，故客户端与服务端在<b>同一个判据</b>上
     * 停止模拟，不再互相纠正。</p>
     *
     * @return 是否受控（受控则调用方应取消本次 tick）
     */
    public static boolean 每tick维持(Projectile 投射物) {
        I受控投射物 状态 = 访问(投射物);
        if (状态 == null || !状态.puellamagi$是否受控()) {
            return false;
        }

        压住运动(投射物);

        // 朝向必须每 tick 写回：否则客户端的朝向插值会让它在原地缓慢回正，
        // 看起来像在挣扎。被推动偏转后由推动方更新锁定值，这里只负责持续写回。
        if (状态.puellamagi$朝向已锁定()) {
            投射物.setYRot(状态.puellamagi$获取锁定偏航());
            投射物.setXRot(状态.puellamagi$获取锁定俯仰());
            投射物.yRotO = 投射物.getYRot();
            投射物.xRotO = 投射物.getXRot();
        }

        if (!投射物.level().isClientSide) {
            // 用世界时刻而非 tickCount 计时：tick 已被取消，tickCount 不再增长，
            // 拿它取模会永远成立或永远不成立。加上实体 id 作偏移，
            // 让同时受控的多发投射物把重播分散到不同 tick，而不是挤在同一 tick 齐发。
            long 时刻 = 投射物.level().getGameTime() + 投射物.getId();
            if (时刻 % 受控重播间隔 == 0) {
                广播受控(投射物, true);
            }
        }
        return true;
    }

    /**
     * 压住一切自主运动。
     *
     * <p>每 tick 都压而不是只在接管时压一次：水流、爆炸、别的 mod 都会给它速度，
     * 压一次它就会缓慢漂走。</p>
     */
    private static void 压住运动(Projectile 投射物) {
        if (投射物.getDeltaMovement().lengthSqr() > 1.0e-9) {
            投射物.setDeltaMovement(Vec3.ZERO);
            投射物.hurtMarked = true;
        }
        投射物.setNoGravity(true);
        if (投射物 instanceof AbstractHurtingProjectile 火球) {
            // 接管 tick 已经切断了火球自行加速的路径，这里是第二道保险：
            // 万一别的代码路径调到了它的位移，留着 power 就会让它自己飞起来。
            火球.accelerationPower = 0;
        }
    }

    // ==================== 推动（以飞行方向为轴的偏转）====================

    /**
     * 给受控中的投射物施加一次冲量，改变"它此后要去哪"。
     *
     * <h3>为什么是偏转而不是平移推走</h3>
     * 平移只改位置、不改朝向：投射物像被无形的手拎着后退，释放后仍朝原方向飞，
     * 于是<b>还会再撞回来</b>。以飞行方向为轴做动量叠加偏转，改的是"它要去哪"，
     * 推够了它自然偏离目标——这才是"用力场把它拨开"的语义。
     *
     * <p>模型细节见 {@link 动量偏转}。惯性质量与冲量大小由调用方按自己的口径给出：
     * 本层不知道"一面盾推得多狠"该是多少，那是能力的设计参数。</p>
     *
     * @return 偏转结论（含新方向与偏转角度），未受控时为 {@code null}
     */
    public static 动量偏转.偏转结果 推动(Projectile 投射物, Vec3 冲量方向,
                                        double 冲量大小, double 惯性质量) {
        I受控投射物 状态 = 访问(投射物);
        if (状态 == null || !状态.puellamagi$是否受控()) {
            return null;
        }

        Vec3 当前方向 = 状态.puellamagi$获取当前方向();
        if (当前方向 == null) {
            当前方向 = 求初始方向(投射物, 状态.puellamagi$获取捕获速度());
        }

        动量偏转.偏转结果 结果 = 动量偏转.求偏转(当前方向, 冲量方向, 冲量大小, 惯性质量);
        状态.puellamagi$设置当前方向(结果.新方向());
        写回锁定朝向(投射物, 状态, 结果.新方向());
        return 结果;
    }

    /** 把方向换算成模型角度并锁定（换算口径收敛在 {@link 动量偏转#求朝向角}）。 */
    private static void 写回锁定朝向(Projectile 投射物, I受控投射物 状态, Vec3 方向) {
        float[] 角 = 动量偏转.求朝向角(方向);
        if (角 == null) {
            return;
        }
        状态.puellamagi$锁定朝向(角[0], 角[1]);
        投射物.setYRot(角[0]);
        投射物.setXRot(角[1]);
        投射物.yRotO = 角[0];
        投射物.xRotO = 角[1];
    }

    // ==================== 释放 ====================

    /**
     * 按"它此刻朝哪 + 原本有多快"还它自由。
     *
     * <p>方向用<b>当前方向</b>而非捕获方向：若期间被推偏过，那次推动就该算数，
     * 否则玩家费力把它拨开、一松手它又朝原方向飞回来。</p>
     */
    public static void 释放(Projectile 投射物) {
        I受控投射物 状态 = 访问(投射物);
        if (状态 == null || !状态.puellamagi$是否受控()) {
            return;
        }
        Vec3 捕获速度 = 状态.puellamagi$获取捕获速度();
        double 速率 = (捕获速度 == null) ? 0.0 : 捕获速度.length();
        Vec3 方向 = 状态.puellamagi$获取当前方向();
        按速度释放(投射物, 方向 == null ? Vec3.ZERO : 方向.scale(速率));
    }

    /**
     * 按调用方<b>完全指定</b>的速度还它自由。
     *
     * <p>存在这个入口是因为"该给它多少速度"是能力的判断而非本层的：屏障要剔除
     * 朝内的分量（否则一支箭能把整面盾磨爆），时停可能要原样还回。本层只负责
     * 把这个决定<b>正确地落实</b>——恢复重力、同步改写火球动力、通知客户端。</p>
     */
    public static void 按速度释放(Projectile 投射物, Vec3 新速度) {
        I受控投射物 状态 = 访问(投射物);
        if (状态 == null || !状态.puellamagi$是否受控()) {
            return;
        }
        Vec3 速度 = (新速度 == null) ? Vec3.ZERO : 新速度;

        // 恢复而非无条件开启重力：火球等本来就无重力，强行给它重力会让它释放后诡异下坠
        投射物.setNoGravity(状态.puellamagi$获取原本无重力());
        投射物.setDeltaMovement(速度);

        // 1.21.1 按当前速度方向加速，只需恢复接管前的加速度大小。
        if (投射物 instanceof AbstractHurtingProjectile 火球) {
            火球.accelerationPower = 状态.puellamagi$获取捕获动力();
        }

        投射物.hurtMarked = true;
        状态.puellamagi$清除受控状态();
        广播受控(投射物, false);
    }

    /**
     * 只清受控状态，不还任何物理量（投射物已不复存在，如被玩家捡走）。
     *
     * <p>与 {@link #释放} 的区别在于"还有没有东西可还"：捡走后实体已被移除，
     * 再给它设速度与重力是对一个幽灵做功。</p>
     */
    public static void 静默注销(Projectile 投射物) {
        I受控投射物 状态 = 访问(投射物);
        if (状态 == null || !状态.puellamagi$是否受控()) {
            return;
        }
        状态.puellamagi$清除受控状态();
        广播受控(投射物, false);
    }

    // ==================== 同步 ====================

    /**
     * 把受控事实广播给追踪该投射物的客户端。
     *
     * <p>发给追踪者而非全服：不在视野内的玩家不渲染它，收了也没用。
     * 位置<b>不</b>随包下发——我们每 tick 用 {@code setPos} 摆位置，
     * 原版实体追踪发现位置变了自会发移动包；自带一份属于重复真相。</p>
     */
    private static void 广播受控(Projectile 投射物, boolean 受控) {
        if (投射物.level().isClientSide) {
            return;
        }
        网络工具.发送给追踪者和自己(投射物, new 受控投射物同步包(投射物.getId(), 受控));
    }
}
