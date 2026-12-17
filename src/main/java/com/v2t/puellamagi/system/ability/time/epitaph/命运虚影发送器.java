                                                                                                                                                                                    package com.v2t.puellamagi.system.ability.time.epitaph;

import com.v2t.puellamagi.core.network.packets.s2c.命运虚影同步包;
import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 命运虚影发送器 —— 把「已作废的命运态」下发给真实线观察者
 *
 * <h3>为什么需要它</h3>
 * <p>时删后世界本体 = 真实线，命运那一份已经<b>作废</b>。既有实现对真实线观察者是
 * 「一律不发命运内容」（帧层剔除时删者命运帧、方块层不发假包），于是时删者眼前干干净净。
 * 但时删的观感主体恰恰是<b>亲眼看着自己被删掉的那段继续走完</b>——作废的内容应当
 * 以虚影呈现，而非消失。本类补上这条下发链。</p>
 *
 * <h3>判据（唯一，不逐类特判）</h3>
 * <p><b>与真实线不符的那份命运态 = 虚影</b>。据此自然分成两类，各自的两份状态本来就都在手边：</p>
 * <ul>
 *   <li><b>命运身</b>：时删者在命运帧里的位置/朝向/动作 vs 他真实的身体。多人时删时
 *       每个时删者的命运身对<b>所有</b>真实线观察者都是虚影（真实线是一条共享的线）。</li>
 *   <li><b>命运方块</b>：{@code 命运方块覆盖表} 里与本体态分歧的位置。分歧集合与
 *       命运线假包<b>共用同一份计算</b>（{@link 方块修正器#收集命运分歧}），不重复算。</li>
 * </ul>
 *
 * <h3>为什么不塞进 复刻帧同步包</h3>
 * <p>客户端判「本体是否被帧驱动」看的就是帧表里有没有自己的 UUID。命运身帧若混进那张表，
 * 本体会被命运帧拖回命运位置——正是此前修好的「时删者位置被拉回」同一病根。故独立包、独立缓存表。</p>
 *
 * <h3>与通用回放框架的边界</h3>
 * <p>「命运 / 虚影」是预知时删的<b>业务概念</b>，通用回放框架（{@code system.replay}）不该认识它。
 * 故本类置于 epitaph 业务层、由 {@code 复刻引擎} 编排调用，{@code 帧驱动器} 一行不改。</p>
 */
public final class 命运虚影发送器 {

    private 命运虚影发送器() {}

    /**
     * 每帧下发虚影数据给真实线观察者
     *
     * <p>调用时机：复刻引擎 tick 中、帧同步包发完之后（此时该帧命运数据均已就绪）。
     * 无时删玩家时直接返回，对非时删流程零成本、零影响。</p>
     *
     * @param session    复刻会话
     * @param frameIndex 当前帧号
     */
    public static void 下发虚影(复刻引擎.复刻会话 session, int frameIndex) {
        if (!session.有时删中玩家()) return;

        ServerLevel level = session.维度;

        // —— 命运身：取每个时删者本帧/上一帧的命运帧 ——
        Map<UUID, 实体帧数据> 命运身当前帧 = new HashMap<>();
        Map<UUID, 实体帧数据> 命运身上一帧 = new HashMap<>();

        Map<UUID, 实体帧数据> 本帧表 = session.录制.获取帧(frameIndex);
        Map<UUID, 实体帧数据> 上帧表 = frameIndex > 0 ? session.录制.获取帧(frameIndex - 1) : null;

        if (本帧表 != null) {
            for (UUID 时删者 : session.时删中玩家) {
                实体帧数据 当前 = 本帧表.get(时删者);
                if (当前 == null) continue;

                命运身当前帧.put(时删者, 当前);
                if (上帧表 != null) {
                    实体帧数据 上一 = 上帧表.get(时删者);
                    if (上一 != null) {
                        命运身上一帧.put(时删者, 上一);
                    }
                }
            }
        }

        // —— 命运方块：与命运线假包共用同一份分歧计算 ——
        Map<BlockPos, BlockState> 虚影方块 = 方块修正器.收集命运分歧(session, level);

        // 两类都空 → 无虚影可发（例：刚进时删、还没产生任何分歧）
        if (命运身当前帧.isEmpty() && 虚影方块.isEmpty()) return;

        命运虚影同步包 packet = new 命运虚影同步包(命运身当前帧, 命运身上一帧, 虚影方块);

        // 只发真实线观察者。视图判定走 复刻引擎.观察者视图判定（唯一收口），命运线观察者零成本跳过。
        for (ServerPlayer 观察者 : level.players()) {
            if (复刻引擎.观察者视图判定(观察者.getUUID(), session) != 世界线视图.真实线) {
                continue;
            }
            网络工具.发送给玩家(观察者, packet);
        }
    }

    /**
     * 通知所有玩家清空虚影（回放/时删结束时调用）
     *
     * <p>发空包即为「清空」信号（见 {@code 命运虚影同步包} 的处理端）。
     * 对所有玩家广播而非只发真实线观察者：结束时会话状态可能已变，
     * 宁可多发一个空包，也不能让谁的客户端残留虚影。</p>
     */
    public static void 通知清空虚影(复刻引擎.复刻会话 session) {
        命运虚影同步包 空包 = new 命运虚影同步包(new HashMap<>(), new HashMap<>(), new HashMap<>());
        for (ServerPlayer 观察者 : session.维度.players()) {
            网络工具.发送给玩家(观察者, 空包);
        }
    }
}
