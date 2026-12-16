package com.v2t.puellamagi.system.ability.time.epitaph;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 时删触发器 — 「进入时间删除」的<b>唯一入口</b>
 *
 * <h3>为什么需要独立一层</h3>
 * <p>"进时删"会有越来越多的触发源：玩家按技能键、录制期间受致命伤、未来某个技能
 * 间接引发。而"能不能进、进了之后怎么走"取决于该玩家<b>当前处在预知流程的哪个阶段</b>，
 * 与触发源无关。若每个触发源各写一遍阶段判断，就会出现 N 份互不一致的分流逻辑。</p>
 *
 * <p>故本类把「阶段 → 该怎么进」收成一处，触发源只需说明<b>是什么原因</b>
 * （{@link 触发原因}），不做任何阶段判断。新增触发源＝新增一个枚举值 + 一处调用，
 * 分流逻辑一行不改。</p>
 *
 * <h3>阶段分流一览</h3>
 * <ul>
 *   <li><b>录制中</b>：立刻收束录制（{@link 预知流程#结束录制并进入等待回放}）并登记
 *       "复刻一开始就进时删"。即"录制途中触发时删 = 当场进时删"——录制是为了产出命运，
 *       触发时删意味着命运到此为止、立即回溯并跳出。</li>
 *   <li><b>等待回放</b>：录制已收束、正等录制组关闭，同样只登记，待复刻开始时结算。</li>
 *   <li><b>复刻中</b>：正常路径，当即进时删。</li>
 *   <li><b>时间删除</b>：已在时删中，不重复进入（第二段"跳到结尾"归技能的关闭分支）。</li>
 *   <li><b>待机</b>：不在自己的预知流程里。若正被他人的回放锁定 → 脱离锁定进时删
 *       （非录制者没有预知状态，时删状态直接由 {@link 复刻引擎} 管）；否则无效果。</li>
 * </ul>
 *
 * <h3>为什么"录制中触发"必须延迟到复刻开始</h3>
 * <p>时删的语义是"从命运里跳出来"，而命运（复刻会话）在录制收束、录制组合并完成后
 * 才存在。录制中那一刻还没有会话可跳出，故只能登记意图，由
 * {@link #复刻开始后结算} 在会话建立的同一 tick 兑现。这是时序约束，不是变通。</p>
 */
public final class 时删触发器 {

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/EraseTrigger");

    /**
     * 进入时删的触发原因
     *
     * <p><b>原因不参与分流，只携带属性</b>。这是避免硬编码的关键：分流逻辑永远只问
     * "阶段是什么"与"原因声明了什么属性"，绝不写 {@code if (原因 == 致命伤)}。
     * 新增触发源＝新增一个枚举值并声明自己的属性，分流代码一行不改。</p>
     */
    public enum 触发原因 {
        /**
         * 玩家主动按下时删技能键。
         *
         * <p>不强制收束全组：这是玩家自己的选择，等同于"我录完了"，
         * 多人时理应与他人一样等所有人结束（见 {@link 预知流程} 说明）。</p>
         */
        玩家按键(false),

        /**
         * 录制期间受到致命伤（本来会要命的那一击）。
         *
         * <p>强制收束全组：这是<b>不可抗</b>的外力，优先级高于任何人的录制意愿——
         * 命运在此刻已经指向死亡，没有"再录一会儿"的余地，全组当场收工进入回放。</p>
         */
        致命伤(true);

        /** 是否要求跳过"等其他人录完"，把整个录制组当场收束 */
        private final boolean 强制收束全组;

        触发原因(boolean 强制收束全组) {
            this.强制收束全组 = 强制收束全组;
        }

        /**
         * 本原因是否要求强制收束整个录制组
         *
         * <p>分流方只读此返回值，不认具体是哪个原因。</p>
         */
        public boolean 是否强制收束全组() {
            return 强制收束全组;
        }
    }

    /**
     * 待复刻开始即进时删的玩家 → 当初的触发原因
     *
     * <p>录制中/等待回放阶段触发时先登记于此，{@link #复刻开始后结算} 消费。
     * 用 Map 而非 Set 是为了把原因带到兑现时刻，日志与未来分化都需要它。</p>
     */
    private static final Map<UUID, 触发原因> 待复刻即进时删 = new ConcurrentHashMap<>();

    private 时删触发器() {}

    // ==================== 唯一入口 ====================

    /**
     * 请求让某个玩家进入时间删除
     *
     * @param player 目标玩家
     * @param 原因   触发来源，仅用于日志与未来分化，不参与分流
     * @return true = 已进入时删或已登记待进；false = 当前状态下无效果
     */
    public static boolean 请求进入时删(ServerPlayer player, 触发原因 原因) {
        UUID 玩家UUID = player.getUUID();
        预知状态管理.阶段 当前阶段 = 预知状态管理.获取阶段(玩家UUID);

        return switch (当前阶段) {
            case 录制中 -> 处理_录制中(player, 原因);
            case 等待回放 -> 登记待进(玩家UUID, 原因);
            case 复刻中 -> 处理_复刻中(player, 原因);
            case 时间删除 -> false;
            case 待机 -> 处理_待机(player, 原因);
        };
    }

    /**
     * 复刻开始后结算登记（由复刻启动流程在同一 tick 调用）
     *
     * <p>此刻这些玩家的阶段已是"复刻中"，故直接走复刻中分支即可，无需另写一套。</p>
     *
     * @param 录制者集合 本次开始复刻的录制组成员
     * @param server     用于按 UUID 取回在线玩家
     */
    public static void 复刻开始后结算(Set<UUID> 录制者集合, MinecraftServer server) {
        for (UUID 玩家UUID : 录制者集合) {
            触发原因 原因 = 待复刻即进时删.remove(玩家UUID);
            if (原因 == null) {
                continue;
            }

            ServerPlayer player = server.getPlayerList().getPlayer(玩家UUID);
            if (player == null) {
                continue;
            }

            处理_复刻中(player, 原因);
        }
    }

    /**
     * 清理某玩家的登记（下线 / 能力被强制终止时调用，避免登记跨会话残留）
     */
    public static void 清理(UUID 玩家UUID) {
        待复刻即进时删.remove(玩家UUID);
    }

    // ==================== 阶段分流 ====================

    /**
     * 录制中触发：收束录制，并登记"复刻一开始就进时删"
     *
     * <p>收束范围由<b>原因自己的属性</b>决定（{@link 触发原因#是否强制收束全组()}）：
     * 普通触发只收束自己、与他人一样等全组录完；强制触发把全组当场收工。
     * 这里不问"是哪个原因"，故新增触发源无需改动本方法。</p>
     */
    private static boolean 处理_录制中(ServerPlayer player, 触发原因 原因) {
        boolean 已收束 = 原因.是否强制收束全组()
                ? 预知流程.强制收束全组(player)
                : 预知流程.结束录制并进入等待回放(player);

        if (!已收束) {
            return false;
        }
        return 登记待进(player.getUUID(), 原因);
    }

    /**
     * 复刻中触发：录制者从命运锁定中脱离，进入时删
     */
    private static boolean 处理_复刻中(ServerPlayer player, 触发原因 原因) {
        UUID 玩家UUID = player.getUUID();
        long 游戏时间 = player.level().getGameTime();

        if (!预知状态管理.开始时间删除(玩家UUID, 游戏时间)) {
            return false;
        }

        if (!复刻引擎.进入时间删除(player)) {
            预知状态管理.取消(玩家UUID);
            return false;
        }

        LOGGER.info("玩家 {} 进入时间删除（原因 {}）",
                player.getName().getString(), 原因);
        return true;
    }

    /**
     * 待机中触发：不在自己的预知流程里，唯一有意义的情形是"正被他人回放锁定"
     */
    private static boolean 处理_待机(ServerPlayer player, 触发原因 原因) {
        if (!复刻引擎.玩家是否被锁定(player.getUUID())) {
            // 不在任何回放中 → 无效果
            return false;
        }

        // 非录制者没有预知状态，时删状态直接由复刻引擎管
        if (!复刻引擎.进入时间删除(player)) {
            return false;
        }

        LOGGER.info("被锁定玩家 {} 脱离锁定进入时间删除（原因 {}）",
                player.getName().getString(), 原因);
        return true;
    }

    // ==================== 登记 ====================

    private static boolean 登记待进(UUID 玩家UUID, 触发原因 原因) {
        待复刻即进时删.put(玩家UUID, 原因);
        LOGGER.info("玩家 {} 已登记「复刻开始即进时删」（原因 {}）", 玩家UUID, 原因);
        return true;
    }
}
