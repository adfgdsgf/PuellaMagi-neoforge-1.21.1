package com.v2t.puellamagi.system.ability.time.epitaph;

import com.v2t.puellamagi.system.replay.recording.录制管理器;
import com.v2t.puellamagi.system.replay.recording.录制组;
import com.v2t.puellamagi.system.replay.recording.录制组管理器;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 预知流程 — 预知能力阶段转换的业务编排（与「谁触发」解耦）
 *
 * <h3>为什么要有这一层</h3>
 * <p>同一段流程会被<b>多个入口</b>触发。"结束录制 → 进入等待回放"这一段，
 * 既可能由玩家再按一次预知键触发，也可能由 {@link 时删触发器} 触发
 * （录制中按时删键、录制中受致命伤）。</p>
 *
 * <p>若把流程留在技能类的私有方法里，第二个入口只能把同样十几行复制一遍 →
 * 两处逻辑各自演化 → 必然腐化。故流程归本类，技能类退化为「按键 → 流程」的转发。</p>
 *
 * <h3>「结束录制」是一个概念，不是一个按键</h3>
 * <p>用户定义：<b>时删是结束录制的其中一种方式</b>。据此，无论触发源是按预知键、按时删键
 * 还是受致命伤，走的都是同一条收束路径，之后由录制组按既有规则决定何时回放——
 * 多人时等所有人都结束，这不是妥协而是正确语义。</p>
 *
 * <h3>当前范围（有意为之，非遗漏）</h3>
 * <p>只收纳了<b>已出现多入口</b>的那一段。"开始录制 / 取消录制"目前仍在
 * {@code 预知技能} 内——它们只有唯一入口（玩家按键），此刻迁入属于无收益地改动
 * 已可用功能。待其出现第二个触发源时再迁入。</p>
 */
public final class 预知流程 {

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/EpitaphFlow");

    private 预知流程() {}

    /**
     * 结束录制，进入等待回放阶段
     *
     * <p>不直接开始复刻：录制组可能还有其他人在录、或处于续接窗口。统一进入"等待回放"，
     * 由 {@code 录制组管理器.tick()} 判定录制组何时关闭并触发真正的回放
     * （多人与单人走同一条路，单人退化为"组里只有自己、下一 tick 即关闭"）。</p>
     *
     * <p>任一步失败都会把该玩家的预知状态取消，避免卡在半开状态。</p>
     *
     * @param player 录制者
     * @return true = 已进入等待回放；false = 未能进入（录制数据为空/不在录制组/状态机拒绝）
     */
    public static boolean 结束录制并进入等待回放(ServerPlayer player) {
        UUID 玩家UUID = player.getUUID();

        录制管理器.录制会话 会话 = 录制管理器.停止录制(玩家UUID);
        if (会话 == null) {
            预知状态管理.取消(玩家UUID);
            return false;
        }

        if (会话.帧数据.获取总帧数() == 0) {
            LOGGER.warn("玩家 {} 录制数据为空，取消", player.getName().getString());
            预知状态管理.取消(玩家UUID);
            return false;
        }

        // 停止录制时录制管理器已调用 录制组管理器.标记录制段结束()
        录制组 组 = 录制组管理器.获取玩家所在录制组(玩家UUID);
        if (组 == null) {
            // 兜底：不该发生（开始录制必然入组）
            LOGGER.warn("玩家 {} 不在录制组中，强制取消", player.getName().getString());
            预知状态管理.取消(玩家UUID);
            return false;
        }

        long 游戏时间 = player.level().getGameTime();
        if (!预知状态管理.进入等待回放(玩家UUID, 游戏时间, 组.获取组ID())) {
            return false;
        }

        LOGGER.info("玩家 {} 结束录制，进入等待回放（录制组 {}）",
                player.getName().getString(), 组.获取组ID());
        return true;
    }

    /**
     * 强制收束整个录制组：把组内<b>所有</b>仍在录制的人一并结束
     *
     * <h3>用途</h3>
     * <p>供"不可抗触发源"使用（当前：录制期间受致命伤）。普通触发（玩家按键）只该收束自己、
     * 与他人一样等全组录完；而不可抗触发意味着命运已定，没有"再录一会儿"的余地。</p>
     *
     * <h3>实现为什么是「逐个走同一条收束路径」而非新加一个强制关组开关</h3>
     * <p>录制组原本只有<b>唯一一种</b>关闭方式：活跃录制数归零 → 续接窗口过期 → 关闭合并。
     * 若为本功能新增一条"跳过窗口直接关组"的旁路，就等于给录制组开了第二个出口——
     * 两条关闭路径各自维护，日后必然出现"一条改了另一条没改"。</p>
     *
     * <p>故此处不碰录制组：只是把每个还在录的人都按<b>正常方式</b>收束掉，活跃数自然归零，
     * 组仍按它原本的规则关闭。代价仅是续接窗口那 2 tick（0.1 秒，与单人按键结束完全相同），
     * 换来的是关闭流程始终只有一条、且所有收尾动作（结束快照/结束世界快照）一个不漏。</p>
     *
     * @param 触发者 受到不可抗触发的那名录制者
     * @return true = 触发者本人已成功收束（组内他人的成败不影响本返回值）
     */
    public static boolean 强制收束全组(ServerPlayer 触发者) {
        录制组 组 = 录制组管理器.获取玩家所在录制组(触发者.getUUID());
        if (组 == null) {
            // 不在录制组 → 退化为只收束自己（也会走兜底取消）
            return 结束录制并进入等待回放(触发者);
        }

        MinecraftServer server = 触发者.getServer();

        // 先复制一份名单：收束过程会改动录制组内部状态，避免边遍历边变动
        List<UUID> 组内成员 = new ArrayList<>(组.获取录制者集合());

        // 触发者本人的结果才是本方法的返回值——他是这次事件的主体
        boolean 触发者已收束 = 结束录制并进入等待回放(触发者);

        for (UUID 成员UUID : 组内成员) {
            if (成员UUID.equals(触发者.getUUID())) continue;
            // 已经结束录制的人不必再动（收束是幂等的，但少做无用功）
            if (!录制管理器.是否录制中(成员UUID)) continue;
            if (server == null) continue;

            ServerPlayer 成员 = server.getPlayerList().getPlayer(成员UUID);
            if (成员 == null) continue;

            结束录制并进入等待回放(成员);
        }

        LOGGER.info("录制组 {} 被强制收束（触发者 {}，组内 {} 人）",
                组.获取组ID(), 触发者.getName().getString(), 组内成员.size());
        return 触发者已收束;
    }
}
