// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/灾厄锚点解析.java

package com.v2t.puellamagi.system.ability.calamity;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.UUID;

/**
 * 灾厄锚点解析（距离锚点的单一解析入口）
 *
 * <h2>它解决什么问题</h2>
 * 灾厄第二层判定的强度只看"目标到某个参照实体的距离"。这个"参照实体"——本类称为
 * <b>距离锚点</b>——当前恒为"标记的来源使用者本人"，但二者本是<b>两个独立语义</b>：
 * <ul>
 *     <li><b>权责归属</b>（来源使用者）：这条标记是谁打的，用于解除变身检查、白名单、未来转移</li>
 *     <li><b>距离锚点</b>：强度按"目标 → 谁"的距离算</li>
 * </ul>
 * 把"距离锚点"从"来源使用者"剥离成一个<b>可解析的概念</b>，就为未来的"灾厄保护技能"
 * 留好了口子：保护期间，把锚点从使用者本人<b>重定向</b>到被保护者，灾厄即变为
 * "谁靠近被保护者谁倒霉"。
 *
 * <h2>为什么是单一解析入口</h2>
 * 调度器与 {@link 灾厄强度计算} 都<b>只认"锚点实体"，不知道"保护"存在</b>。所有
 * "这条标记此刻该按谁算距离"的差异，全部收敛在本类内部。未来无论是普通标记、
 * 灾厄保护、还是更复杂的多人保护/领域锚点，调用方代码都一个字不用改——只改本类。
 *
 * <h2>本期范围</h2>
 * 本期只落地"锚点可重定向"这层抽象，<b>恒返回来源使用者本人</b>。灾厄保护技能本身
 * （释放、选定对象、保护状态数据、网络同步）延后实现，届时在 {@link #解析锚点} 内
 * 加一步"该使用者是否处于保护激活态 → 是则返回被保护者"，主链路无需改动。
 *
 * <p>设计为静态无状态服务而非抽象基类：解析逻辑是"输入标记、输出锚点实体"的纯查询，
 * 差异只在数据来源（保护状态），不在算法结构，无需子类。</p>
 */
public final class 灾厄锚点解析 {

    private 灾厄锚点解析() {}

    /**
     * 解析一条标记此刻的"距离锚点"实体
     *
     * <p>调度器在算强度前调用本方法拿到锚点，再把锚点交给 {@link 灾厄强度计算}。
     * 返回 {@code null} 表示锚点当前不在场（如来源使用者下线/跨维度卸载），
     * 此时强度计算会据此判定"距离无限远 → 不发作"，无需调用方特判。</p>
     *
     * @param 标记   目标身上的某一条标记
     * @param server 服务器实例（用于按 UUID 查找在线玩家）
     * @return 该标记此刻的距离锚点实体；不在场返回 {@code null}
     */
    public static Entity 解析锚点(灾厄标记 标记, MinecraftServer server) {
        if (标记 == null || server == null) return null;

        UUID 来源使用者UUID = 标记.获取来源使用者UUID();

        // —— 未来接入点：灾厄保护 ——
        // 此处将来加入：若"来源使用者"处于保护激活态，则解析其"被保护者"并返回该实体。
        // 例如（伪代码，待保护状态数据建立后实现）：
        //   UUID 被保护者 = 灾厄保护状态.查询被保护者(来源使用者UUID);
        //   if (被保护者 != null) return 查找在场实体(被保护者, server);
        // 在此之前，锚点恒为来源使用者本人。

        return 查找来源使用者(来源使用者UUID, server);
    }

    /**
     * 按 UUID 查找来源使用者（当前锚点的默认实现）
     *
     * <p>来源使用者一定是玩家（标记只能由玩家释放），因此只在玩家列表中查找。
     * 玩家下线/跨维度卸载时返回 {@code null}，交由上层按"不在场"处理。</p>
     */
    private static ServerPlayer 查找来源使用者(UUID 使用者UUID, MinecraftServer server) {
        if (使用者UUID == null) return null;
        return server.getPlayerList().getPlayer(使用者UUID);
    }

    /**
     * 解析"驱动目标本次发作的那条标记"的<b>元灾厄能力者（来源使用者）</b>
     *
     * <p>用于伤害公式：攻击力始终取自元灾厄能力者本人（区别于会被保护重定向的距离锚点）。
     * 选取规则与 {@code 灾厄调度器} 一致——遍历目标全部标记，取强度最大者的来源使用者。
     * 灾厄的 {@code 执行(目标,level,强度)} 不持有具体标记，故由本方法据目标统一反查，逻辑收口一处。</p>
     *
     * @param 目标   被标记的实体
     * @param server 服务器实例
     * @return 最强标记的来源使用者实体；目标无标记/来源都不在场时返回 {@code null}
     */
    public static Entity 解析目标主来源使用者(LivingEntity 目标, MinecraftServer server) {
        if (目标 == null || server == null) return null;

        Map<UUID, 灾厄标记> 来源表 = 灾厄标记管理器.获取目标标记(server, 目标.getUUID());
        if (来源表 == null || 来源表.isEmpty()) return null;

        ServerPlayer 最强来源 = null;
        float 最强强度 = -1f;
        for (灾厄标记 标记 : 来源表.values()) {
            ServerPlayer 来源 = 查找来源使用者(标记.获取来源使用者UUID(), server);
            // 用与调度器同一套强度计算，但锚点仍走 解析锚点（保护时锚点≠来源，强度按锚点算）
            Entity 锚点 = 解析锚点(标记, server);
            float 强度 = 灾厄强度计算.计算强度(标记, 目标, 锚点);
            if (强度 > 最强强度) {
                最强强度 = 强度;
                最强来源 = 来源;
            }
        }
        return 最强来源;
    }

    /**
     * 解析"驱动目标本次发作的那条标记"的<b>贴近度</b>（线性原始量 0~1）
     *
     * <p>用于伤害公式的动态倍率：动态倍率按贴近度缩放（不按强度——强度是贴近度经威胁曲线
     * 弯折的结果，专管发作频率/卡池）。选取规则与 {@link #解析目标主来源使用者} 一致：
     * 遍历目标全部标记取最贴近者。贴近度按"目标→锚点"算（保护时锚点会重定向），
     * 与攻击力取来源使用者是两个独立语义。</p>
     *
     * @param 目标   被标记的实体
     * @param server 服务器实例
     * @return 最强标记的贴近度；目标无标记/锚点都不在场时返回 0
     */
    public static float 解析目标主贴近度(LivingEntity 目标, MinecraftServer server) {
        if (目标 == null || server == null) return 0f;

        Map<UUID, 灾厄标记> 来源表 = 灾厄标记管理器.获取目标标记(server, 目标.getUUID());
        if (来源表 == null || 来源表.isEmpty()) return 0f;

        float 最贴近 = 0f;
        for (灾厄标记 标记 : 来源表.values()) {
            Entity 锚点 = 解析锚点(标记, server);
            float 贴近度 = 灾厄强度计算.计算贴近度(标记, 目标, 锚点);
            if (贴近度 > 最贴近) 最贴近 = 贴近度;
        }
        return 最贴近;
    }
}
