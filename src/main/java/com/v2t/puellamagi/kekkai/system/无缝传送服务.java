// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/system/无缝传送服务.java

package com.v2t.puellamagi.kekkai.system;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.kekkai.config.结界配置;
import com.v2t.puellamagi.kekkai.net.就绪询问包;
import com.v2t.puellamagi.kekkai.net.无缝切换包;
import com.v2t.puellamagi.kekkai.结界常量;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 把玩家从一个维度搬到另一个维度，<b>不弹加载屏、不重建客户端世界</b>。
 *
 * <h2>为什么不能用 {@code Entity#changeDimension}</h2>
 * 原版那套会做四件我们不要的事：
 * <ol>
 *   <li>发 {@code ClientboundRespawnPacket} —— 客户端据此销毁并重建
 *       {@code ClientLevel}，弹出"正在加载地形"。这一条就足以否决整个方案。</li>
 *   <li>触发下界传送门的坐标缩放与 {@code PortalInfo} 计算 —— 结界的坐标映射
 *       是我们自己的纯平移，不需要也不能让原版插手。</li>
 *   <li>重置玩家的部分状态（火焰、传送门冷却、成就"我们需要再深入一点"）。</li>
 *   <li>把玩家整个<b>重新创建</b>一遍（旧版本行为）或走一套复杂的实体转移。</li>
 * </ol>
 *
 * <h2>三步握手</h2>
 * <pre>
 * 服务端                                客户端
 *   ①  世界预热包 + 跨维度区块包  ──▶   建 ClientLevel，塞区块
 *   ②  就绪询问包               ──▶
 *                               ◀──   区块就绪回报包（带序号）
 *   ③  搬服务端实体 + 无缝切换包 ──▶   换指针、设位置
 * </pre>
 *
 * <p>为什么必须等客户端回报，而不是服务端推完就切：推区块只是<b>发出</b>，
 * 到达取决于网络。若不等回报就切指针，弱网玩家会在虚空里站上几秒
 * （区块还在路上），而这正是"无缝"要消灭的观感。</p>
 *
 * <h2>为什么序号是必须的</h2>
 * 一次战斗里玩家可能连续进出结界数次。若回报包不带序号，一个<b>迟到的</b>
 * 上次回报会被当成本次的答复，于是本次还没推完区块就切了过去。
 * 序号让"这是对哪一次询问的答复"变得明确，过期回报直接丢弃。
 */
public final class 无缝传送服务 {

    private 无缝传送服务() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 一次进行中的切换。
     *
     * <p>为什么要把目标位置存下来而不是等回报时再算：从发起到回报之间有
     * 半个 RTT，期间结界的宿主中心可能移动（跟随型结界）。若那时重算，
     * 玩家会落到与"当初决定要送他去的地方"不同的位置。<b>决策的那一刻</b>
     * 就是唯一真相。</p>
     */
    private record 待处理切换(int 序号,
                              ServerLevel 目标世界,
                              Vec3 目标位置,
                              boolean 清除速度,
                              @Nullable Float 目标朝向,
                              long 发起时刻) {
    }

    /** 玩家 → 他正在等待的那次切换。一个玩家同时只能有一次进行中的切换。 */
    private static final Map<UUID, 待处理切换> 进行中 = new HashMap<>();

    /** 序号发号器。溢出无害：只需在"迟到的旧回报"这个时间尺度上唯一。 */
    private static int 下一序号 = 0;

    // ==================== 传送方式 ====================

    /**
     * 一次切换该走哪条路。
     *
     * <h3>为什么这件事必须由调用方声明，而不是本服务自己判断</h3>
     * 两条路的区别不在"技术上能不能等"，而在<b>客户端此刻在哪个世界</b>——
     * 而那件事只有发起方知道：
     * <ul>
     *   <li>命令、技能、送出：客户端还在原世界老老实实待着，等得起，
     *       也<b>必须</b>等（区块没到就切过去就是站在虚空里）。</li>
     *   <li>玩家自己走进窗口面：客户端已经在
     *       {@code 客户端穿越管理器} 里<b>当帧把自己切过去了</b>，
     *       服务端此刻是<b>落后的那一方</b>。</li>
     * </ul>
     *
     * <p>本服务无法从参数里推出自己处在哪种情形（{@code 目标世界} 两条路都一样），
     * 硬要猜就得去问客户端状态——那是服务端不该有的依赖。故做成显式声明。</p>
     */
    public enum 传送方式 {
        /**
         * 三步握手：推区块 → 等回报 → 搬人（见类注释）。
         *
         * <p>默认方式。凡是"客户端并不知道自己要被搬走"的场合都用它。</p>
         */
        握手,

        /**
         * 立即搬运，<b>不等回报</b>（见 {@link #立即切换}）。
         *
         * <p>仅用于客户端已经自行切过去、服务端在追赶的情形。</p>
         */
        立即
    }

    // ==================== 发起 ====================

    /**
     * 发起一次无缝切换。
     *
     * <p>调用后不会立刻传送——本方法只走完第①②步，真正的搬运发生在
     * 收到客户端回报（{@link #收到就绪回报}）或握手超时（{@link #服务端tick}）时。</p>
     *
     * <p>调用方<b>不应</b>假设返回后玩家已在目标维度。若有后续逻辑依赖
     * "人已经进去了"，应挂在结界的阶段推进上，而不是紧跟本调用之后。</p>
     *
     * @param 玩家       要搬的玩家
     * @param 目标世界   目标维度（必须已加载）
     * @param 目标位置   目标维度里的落点
     * @param 清除速度   是否清零速度（卷入=true，鬼打墙折返=false）
     * @param 预推半径   预推区块半径；传负数表示用配置默认值
     */
    public static void 发起切换(ServerPlayer 玩家,
                                ServerLevel 目标世界,
                                Vec3 目标位置,
                                boolean 清除速度,
                                int 预推半径) {
        发起切换(玩家, 目标世界, 目标位置, 清除速度, 预推半径, null);
    }

    /**
     * 发起一次无缝切换，并<b>指定落地朝向</b>。
     *
     * <h3>为什么朝向要一路带到这里，而不是切换完再单独设一次</h3>
     * 切换是异步的（要等客户端回报区块就绪，见类注释）。若在发起处就把视角转好，
     * 那么在等待的那半个 RTT 里玩家会先被扭一下头、然后才换世界——
     * 视角与景物错开的那几帧正是无缝要消灭的东西。
     *
     * <p>而若等切换完成后再补一个"设视角"的包，客户端会收到两个包：
     * 先换世界（视角还是旧的），再转视角。两包之间的那一帧同样是错的，
     * 且这次错在结界内部——玩家会看到构图先歪一下再摆正。</p>
     *
     * <p>故朝向必须与位置<b>同一个包</b>送到客户端，在换指针的同一帧生效。</p>
     *
     * @param 目标朝向 落地后的 yaw（度）；{@code null} 表示保持当前视角
     *                 （鬼打墙折返必须传 null——那种穿越玩家不该察觉）
     */
    public static void 发起切换(ServerPlayer 玩家,
                                ServerLevel 目标世界,
                                Vec3 目标位置,
                                boolean 清除速度,
                                int 预推半径,
                                @Nullable Float 目标朝向) {
        int 半径 = 预推半径 >= 0 ? 预推半径 : 结界配置.获取预推区块半径();
        int 序号 = 下一序号++;

        // ---- 第①步：让客户端建好世界，并把落点周围的区块送过去 ----
        跨维度区块推送器.预热世界(玩家, 目标世界);
        int 已推 = 跨维度区块推送器.推送区块(玩家, 目标世界,
                new ChunkPos(net.minecraft.core.BlockPos.containing(目标位置)), 半径);

        // ---- 第②步：问客户端收齐了没 ----
        // 询问包排在区块包之后发出。同一个通道保序，故客户端处理到询问包时，
        // 前面那些区块包必然已处理完毕——这是"回报即代表收齐"的依据。
        网络工具.发送给玩家(玩家, new 就绪询问包(序号));

        进行中.put(玩家.getUUID(), new 待处理切换(
                序号, 目标世界, 目标位置, 清除速度, 目标朝向,
                玩家.serverLevel().getGameTime()));

        PuellaMagi.LOGGER.debug("[结界] 发起无缝切换 玩家={} 目标={} 区块数={} 序号={}",
                玩家.getName().getString(), 目标世界.dimension().location(), 已推, 序号);
    }

    // ==================== 回报 ====================

    /**
     * 客户端报告区块已就绪。
     *
     * <p>序号不匹配就丢弃——那是上一次切换的迟到答复（理由见类注释）。</p>
     */
    public static void 收到就绪回报(ServerPlayer 玩家, int 序号) {
        待处理切换 切换 = 进行中.get(玩家.getUUID());
        if (切换 == null) {
            return;
        }
        if (切换.序号() != 序号) {
            PuellaMagi.LOGGER.debug("[结界] 丢弃过期就绪回报 玩家={} 收到={} 期待={}",
                    玩家.getName().getString(), 序号, 切换.序号());
            return;
        }
        进行中.remove(玩家.getUUID());
        执行切换(玩家, 切换);
    }

    // ==================== 超时 ====================

    /**
     * 每 tick 检查握手超时。
     *
     * <p>没有超时兜底的话，一个丢包就会让玩家永久卡在"技能已释放、人没进去"
     * 的状态——资源扣了、动画播了、结界也开了，唯独主角不在场。
     * 超时后的行为由配置决定（见 {@code 结界配置#是否超时仍切换} 的说明）。</p>
     */
    public static void 服务端tick(net.minecraft.server.MinecraftServer server) {
        if (进行中.isEmpty()) {
            return;
        }
        int 超时 = 结界配置.获取握手超时();
        boolean 仍切换 = 结界配置.是否超时仍切换();

        // 复制键集合：下面会在遍历中移除条目
        for (UUID uuid : new java.util.ArrayList<>(进行中.keySet())) {
            待处理切换 切换 = 进行中.get(uuid);
            if (切换 == null) {
                continue;
            }
            ServerPlayer 玩家 = server.getPlayerList().getPlayer(uuid);
            if (玩家 == null) {
                // 玩家下线了，这次切换没有意义
                进行中.remove(uuid);
                continue;
            }
            long 已过 = 玩家.serverLevel().getGameTime() - 切换.发起时刻();
            if (已过 < 超时) {
                continue;
            }

            进行中.remove(uuid);
            if (仍切换) {
                PuellaMagi.LOGGER.warn("[结界] 握手超时仍切换 玩家={} 已等={}tick",
                        玩家.getName().getString(), 已过);
                执行切换(玩家, 切换);
            } else {
                PuellaMagi.LOGGER.warn("[结界] 握手超时放弃切换 玩家={}",
                        玩家.getName().getString());
            }
        }
    }

    // ==================== 立即 ====================

    /**
     * 不握手，<b>当场</b>把服务端实体搬过去。
     *
     * <h3>为什么这条路径必须存在</h3>
     * 玩家自己走进窗口面时，客户端已经在那一帧把世界指针切了过去
     * （{@code 客户端穿越管理器}），此后它上报的移动全部是<b>结界坐标系</b>的。
     * 而服务端若还在走三步握手，就要在宿主世界里多待几十 tick，
     * 这段时间里它收到的每个移动包都是一次几千格的跳变——
     * 原版的移动校验会把人"拽回"宿主世界的旧位置，
     * 表现为走进去之后被反复弹回门口。
     *
     * <p>换句话说：客户端一旦自行切换，服务端的落后就<b>不再是延迟，而是错误</b>。
     * 握手在这里不但没有价值，还是故障来源。</p>
     *
     * <h3>不等回报为什么这次是安全的</h3>
     * 握手要等的是"客户端手里有没有目标世界的区块"。而这条路径的前提恰恰是
     * 客户端<b>已经切过去并且画出来了</b>——它自己就是那个问题的肯定答复。
     * 结界世界与其区块在结界<b>展开</b>那一刻就随窥视预热推送过去了
     * （见 {@code 结界管理器#为窥视预热}），根本不在穿越的关键路径上。
     *
     * <h3>为什么这条路径<b>绝不</b>发 无缝切换包</h3>
     * 那个包会让客户端执行 {@code 玩家.setPos(包里的坐标)}
     * （见 {@code 无缝切换包#handle}）。而客户端此刻<b>已经在目标世界里往前走了</b>
     * 若干帧，包里那个坐标是它在<b>穿面那一刻</b>算出来的落点——比它现在的位置靠后。
     *
     * <p>于是那次 setPos 就是一次<b>把人往回拽</b>的操作。幅度等于这段时间走过的距离
     * （零点几格），且取决于当帧延迟，故时机与幅度都不固定 —— 这正是
     * 「进门时被拉扯一下」的直接成因。</p>
     *
     * <p>曾经把它当作"对账"（用服务端结论抹平客户端预测的亚格级差异），那是<b>错的</b>：
     * 在这条路径上客户端的位置不是预测，而是<b>既成事实</b>。它是唯一真相，
     * 服务端的职责是跟上它，而不是改写它。真正的越权由 {@code 落实客户端穿越}
     * 那两道校验（起点必须在玩家附近、必须真的穿过一张此刻可穿越的面）挡住，
     * 不靠事后拽回来。</p>
     *
     * @param 目标位置 服务端自己算出的落点。只用于<b>服务端实体</b>落地，
     *                 不下发给客户端（理由见上）。它与客户端的位置差着几帧的位移，
     *                 而那点差异会由客户端后续的移动包自然抹平
     */
    public static void 立即切换(ServerPlayer 玩家,
                                ServerLevel 目标世界,
                                Vec3 目标位置,
                                boolean 清除速度,
                                @Nullable Float 目标朝向) {
        // 丢掉这名玩家可能还挂着的旧握手。不丢的话，那次握手的回报（或超时）
        // 会在本次搬运之后再搬一遍，把人送到<b>上一次</b>决定的落点去。
        进行中.remove(玩家.getUUID());

        // 只搬服务端实体，<b>不</b>走 执行切换 —— 那个方法末尾会发 无缝切换包，
        // 而这条路径必须不发（理由见方法注释）。
        //
        // 清除速度一律传 false，无视调用方传进来的值：玩家是<b>正走着</b>进来的，
        // 他的速度是真实且正确的。服务端单方面清零会与客户端不一致，
        // 而下一个移动包又会把它改回来——中间那一 tick 的分歧足以让原版的
        // 移动校验产生一次修正包，症状同样是被拉一下。
        搬运玩家(玩家, 目标世界, 目标位置, false, 目标朝向);

        PuellaMagi.LOGGER.debug("[结界] 立即切换（客户端已自切，不回写位置）玩家={} 目标={}",
                玩家.getName().getString(), 目标世界.dimension().location());
    }

    // ==================== 执行 ====================

    /**
     * 第③步：让客户端换指针，然后把服务端实体搬过去。
     *
     * <h3>为什么顺序必须是「客户端先、服务端后」</h3>
     * 决定这个顺序的不是"谁更权威"，而是<b>区块包会落进哪个世界</b>。
     *
     * <p>客户端处理原版区块包的那套代码写死了操作 {@code 连接.level}
     * （见 {@code 客户端世界池#切换到} 里关于"收包落点"的说明），而
     * {@code 搬运玩家} 内部的 {@code teleportTo} 一旦跨维度，服务端就会
     * <b>立刻开始推送目标维度的区块</b>。</p>
     *
     * <p>于是若先搬服务端：那些目标维度的区块包排在切换包<b>之前</b>发出，
     * 客户端处理它们时 {@code 连接.level} 还指着<b>源</b>世界——一整批目标地形
     * 被写进了源世界，而随后切过去的目标世界是空的。症状是"到了那边只剩天空盒"，
     * 且<b>不会自愈</b>：服务端认为区块已经发过了，不会再发一遍。</p>
     *
     * <p>反过来先发切换包则天然正确，靠的是<b>同一通道保序</b>这条性质：
     * 切换包之前发出的一切都是源维度的数据（客户端那时还在源世界处理它们），
     * 之后发出的一切都是目标维度的数据（客户端已经切完）。分界线正是这个包本身。</p>
     *
     * <h3>那"客户端先切会收到源世界的更新"这个担心呢</h3>
     * 曾经的注释以此为由把顺序定成服务端优先。那个担心忽略了保序：
     * 源世界的更新<b>全部排在切换包之前</b>，不可能在切换之后才被处理。
     *
     * <p>而客户端抢先几毫秒到达目标位置也不构成问题：{@code 搬运玩家} 紧跟在
     * 发包之后、<b>同一 tick 内</b>完成，中间不可能夹进一个客户端移动包，
     * 故不会触发原版的"位置不合法"修正。</p>
     */
    private static void 执行切换(ServerPlayer 玩家, 待处理切换 切换) {
        ServerLevel 目标 = 切换.目标世界();
        Vec3 位置 = 切换.目标位置();

        // ---- 保险：再确认一次客户端已备好目标世界 ----
        //
        // 预热是幂等的（客户端池里有条目就直接返回），故重发无害。
        // 而它挡住的是一类<b>不可自愈</b>的故障：若第①步的预热包因任何原因
        // 未生效，客户端收到切换包时会发现池里没有目标世界而放弃切换——
        // 于此同时服务端<b>已经把玩家搬过去了</b>。结果是服务端认为他在结界里、
        // 客户端还在用宿主世界渲染，坐标却是结界坐标：画面错乱且怎么走都回不来。
        //
        // 重发一次的代价是一个小包，换来的是"客户端一定有路可切"。
        跨维度区块推送器.预热世界(玩家, 目标);

        // ---- 客户端侧：必须在服务端搬运<b>之前</b>（理由见方法注释） ----
        网络工具.发送给玩家(玩家, new 无缝切换包(
                目标.dimension(), 位置.x, 位置.y, 位置.z,
                切换.清除速度(), 切换.目标朝向()));

        // ---- 服务端侧 ----
        搬运玩家(玩家, 目标, 位置, 切换.清除速度(), 切换.目标朝向());

        PuellaMagi.LOGGER.debug("[结界] 无缝切换完成 玩家={} 维度={} 位置={}",
                玩家.getName().getString(), 目标.dimension().location(), 位置);
    }

    /**
     * 把 {@link ServerPlayer} 从当前世界搬到目标世界。
     *
     * <h3>为什么用 {@code teleportTo(ServerLevel, ...)} 而不是手工搬</h3>
     * 手工搬（{@code removeEntity} → {@code setLevel} → {@code addDuringTeleport}）
     * 需要正确处理实体追踪器、区块票据、玩家列表、能力同步等至少六处状态，
     * 每一处漏掉都会留下难以定位的残留。Forge 的 {@code teleportTo} 重载
     * 已经把这些做对了。
     *
     * <p>它<b>会</b>发 respawn 包——这正是要靠 Mixin
     * （{@code KekkaiRespawnSuppressMixin}）在无缝切换期间拦掉的那一个包。
     * 用"借用原版流程 + 精确拦掉一个包"替代"重写整套流程"，
     * 需要维护的表面积小得多。</p>
     *
     * <p>同维度的情况（鬼打墙折返）不走 teleportTo：那会白白触发一次
     * 跨维度流程的开销。直接设位置即可。</p>
     */
    private static void 搬运玩家(ServerPlayer 玩家, ServerLevel 目标,
                                 Vec3 位置, boolean 清除速度,
                                 @Nullable Float 目标朝向) {
        boolean 跨维度 = 玩家.serverLevel() != 目标;
        float yaw = 目标朝向 != null ? 目标朝向 : 玩家.getYRot();

        // 无论哪条路径，都要先立起抑制标记：teleportTo 内部会发 respawn 包，
        // Mixin 靠这个标记判断该不该拦。标记必须在调用前立起、调用后落下，
        // 否则会误拦真正的死亡重生（那会让玩家死后卡在黑屏）。
        无缝切换标记.开始(玩家.getUUID());
        try {
            if (跨维度) {
                玩家.teleportTo(目标, 位置.x, 位置.y, 位置.z,
                        yaw, 玩家.getXRot());
            } else {
                玩家.teleportTo(位置.x, 位置.y, 位置.z);
                // 同维度那个重载不接受朝向，故单独设。
                // setYHeadRot 也要跟上：只设 yRot 会让身体转了而头没转，
                // 表现为别的玩家看到你脖子扭着走路。
                if (目标朝向 != null) {
                    玩家.setYRot(yaw);
                    玩家.setYHeadRot(yaw);
                }
            }
        } finally {
            无缝切换标记.结束(玩家.getUUID());
        }

        // ---- 清掉原版留下的「等客户端确认传送」状态 ----
        //
        // 上面那次 teleportTo 内部调了 connection.teleport(...)。它发的位置包已被
        // KekkaiRespawnSuppressMixin 拦掉，但那个方法<b>还顺手赋了一个字段</b>：
        // awaitingPositionFromClient。这一步与包发不发无关，拦包拦不掉它。
        //
        // 留着它的后果：handleMovePlayer 第一行就是
        //
        //     if (this.awaitingPositionFromClient != null) { ...; return; }
        //
        // 即在客户端回 AcceptTeleportation 之前，服务端<b>丢弃玩家的全部移动包</b>，
        // 而客户端永远不会回 —— 那个包被我们拦了，它压根不知道有过一次传送。
        // 于是要等满 20 tick 才会超时重发（同样被拦），循环下去。
        //
        // 症状：进门之后有一小段时间服务端不认玩家的位移，客户端预测出去、
        // 服务端按旧位置算，表现成「像被打断/顿了一下」。这与「被拉回」是
        // <b>两个不同的机制</b>：拉回是位置包的 setPos，顿一下是移动包被丢弃。
        // 上一轮只修了前者，所以症状从「拉扯」变成了「停顿」而没有消失。
        //
        // 沉浸式传送门对同一件事的处理是 cancelTeleportRequest()（同样是把这个
        // 字段置 null），在 ServerTeleportationManager#teleportPlayer 里换维度后
        // 立刻调用。这是绕开原版传送流程之后必须自己负责的收尾。
        ((com.v2t.puellamagi.mixin.kekkai.access.KekkaiConnectionAwaitAccessor) 玩家.connection)
                .puellamagi$setAwaitingPositionFromClient(null);
        // 原版在客户端确认跨维度传送时清除该状态。无缝切换在服务端完成确认。
        if (跨维度 && 玩家.serverLevel() == 目标 && 玩家.isChangingDimension()) {
            玩家.hasChangedDimension();
        }

        // 让连接内部记录的「玩家上次已知位置」对齐到新坐标。
        //
        // 不对齐的话，服务端下一 tick 拿旧坐标与新坐标做移动合法性校验，
        // 跨维度那几千格的差值会被判成「移动过快」，于是发一个修正包把人拽回去
        // —— 又变回上一轮那个「被拉扯」的症状，只是触发者换成了反作弊。
        //
        // IP 在 teleportPlayer 末尾同样调 connection.resetPosition()。
        玩家.connection.resetPosition();

        if (清除速度) {
            玩家.setDeltaMovement(Vec3.ZERO);
            // hurtMarked 会让服务端下一 tick 给客户端补发一个速度包，
            // 把我们刚清掉的速度又同步一遍（值是对的，但会额外触发一次
            // 客户端的速度插值）。清速度时顺手压掉。
            玩家.hurtMarked = false;
        }

        // 让客户端的区块缓存中心跟过去。
        //
        // <h3>为什么这个包在本系统里几乎是空操作，却仍然要发</h3>
        // 客户端的区块存储已被换成 {@code 结界区块存储}（按 Map 存，没有"中心"
        // 这个概念），其 {@code updateViewCenter} 是刻意留空的——原版那个实现会
        // <b>把新中心视距外的区块全部丢弃</b>，而这里发过去的是结界维度的坐标，
        // 落在宿主世界的存储上就是一次全量清空（症状："出来之后只剩天空盒"）。
        //
        // 既然如此还发它，是因为协议一致性：原版服务端在传送后一定会发这个包，
        // 其它模组（以及原版自己的若干统计）可能据此判断"客户端视图在哪"。
        // 少发一个原版必发的包，是一类无法预料的兼容性风险；
        // 而发出去的代价现在是零。
        玩家.connection.send(new net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket(
                net.minecraft.util.Mth.floor(位置.x) >> 4,
                net.minecraft.util.Mth.floor(位置.z) >> 4));
    }

    // ==================== 清理 ====================

    /**
     * 玩家下线时清掉他的待处理切换。
     *
     * <p>不清的话，{@link #进行中} 会一直持有他的 UUID 与一个 {@code ServerLevel}
     * 引用。前者是内存泄漏，后者更糟：若那个维度被卸载，引用会让它无法被回收。</p>
     */
    public static void 玩家下线(UUID 玩家UUID) {
        进行中.remove(玩家UUID);
    }

    /** 服务器停止时清空。 */
    public static void 清除全部() {
        进行中.clear();
    }

    /** 此玩家是否有正在进行的无缝切换（调试用）。 */
    public static boolean 是否正在切换(UUID 玩家UUID) {
        return 进行中.containsKey(玩家UUID);
    }

    @Nullable
    public static Integer 查看序号(UUID 玩家UUID) {
        待处理切换 切换 = 进行中.get(玩家UUID);
        return 切换 != null ? 切换.序号() : 结界常量.无待处理切换;
    }
}
