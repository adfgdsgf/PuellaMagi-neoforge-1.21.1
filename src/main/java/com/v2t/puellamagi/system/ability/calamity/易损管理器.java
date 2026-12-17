// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/易损管理器.java

package com.v2t.puellamagi.system.ability.calamity;

import com.v2t.puellamagi.core.config.灾厄配置;
import com.v2t.puellamagi.foundation.math.数学工具;
import com.v2t.puellamagi.foundation.math.时间累积工具;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 易损管理器（易损倍率的对外门面 + 累积/衰减驱动）
 *
 * <h2>易损是什么</h2>
 * 挂在被灾厄盯上目标身上的"脆弱倍率"，作为灾厄伤害公式的一个<b>独立乘区</b>
 * （见 {@link 灾厄伤害计算}）。它<b>随时间累积</b>，不走原版 MobEffect。
 *
 * <h2>累积 / 衰减规则（基于贴近度，与强度平级）</h2>
 * <ul>
 *     <li><b>涨</b>：目标被标记 且 在范围内（贴近度>0）→ 易损按贴近度累积，<b>越近涨越快</b>。
 *         "涨多快"由三档<b>叠满秒数</b>（远/中/近）经三点折线按贴近度插值得出（见 {@link 灾厄配置}）。</li>
 *     <li><b>跌</b>：目标无标记 或 在范围外 → 易损<b>逐渐衰减</b>到最低1.0（不立即归零），
 *         退速由"退完秒数"决定。降到最低即从数据中移除。</li>
 * </ul>
 *
 * <h2>易损直接读贴近度、不读强度（关键）</h2>
 * 贴近度是唯一原始量（见 {@link 灾厄强度计算#计算贴近度}）。强度、动态倍率、易损涨速
 * 三者<b>平级</b>各自基于贴近度，互不挂靠。易损若改读"强度"，就会被强度的曲线（半程威胁度）
 * 悄悄牵连——调强度曲线本只想改发作频率，却连带改了易损涨速。故此处<b>只读贴近度</b>。
 *
 * <h2>为什么要独立遍历（不能只搭调度器）</h2>
 * 标记被清除后易损要"慢慢退"，于是会有"无标记但易损未退完"的目标——它们不在标记表里，
 * 调度器扫不到。故本管理器每周期遍历的是<b>标记表目标 ∪ 易损表目标</b>的并集。
 *
 * <p>"随时间涨/跌"的纯算法复用通用的 {@link 时间累积工具}，本类只提供业务数值与曲线。</p>
 */
public final class 易损管理器 {

    private 易损管理器() {}

    // ==================== 业务数值 ====================

    /** 易损倍率最低值（无易损时）。作为伤害乘区，1.0 表示不影响伤害。固定不可配，是公式的语义基准 */
    public static final float 最低倍率 = 1.0f;

    /**
     * 一个驱动周期相当于多少秒
     *
     * <p>驱动与调度器同周期（{@link 灾厄调度器#调度周期} tick），原版 20 tick/秒。
     * 配置里的"叠满秒数/退完秒数"按真实秒填写，本常量负责把秒换算成"每周期该涨/跌多少"，
     * 让玩家配的秒数与游戏内实际耗时一致。</p>
     */
    private static final double 周期秒数 = 灾厄调度器.调度周期 / 20.0;

    // 上限/叠满秒数/退完秒数均从 灾厄配置 读取，玩家可在 config 自行调整

    // ==================== 查询（供伤害公式调用） ====================

    /**
     * 查询目标当前的易损倍率；无记录返回 {@link #最低倍率}
     */
    public static float 获取易损倍率(MinecraftServer server, UUID 目标UUID) {
        if (server == null || 目标UUID == null) return 最低倍率;
        float 值 = 易损世界数据.获取(server).获取易损值(目标UUID);
        return 值 <= 0f ? 最低倍率 : 值;
    }

    // ==================== 驱动（每周期调用一次） ====================

    /**
     * 驱动一次全表的易损累积/衰减
     *
     * <p>遍历"标记表目标 ∪ 易损表目标"：被标记且在范围内→涨；否则→跌，跌到最低即移除。</p>
     *
     * @param server 服务器实例
     */
    public static void 驱动(MinecraftServer server) {
        if (server == null) return;

        易损世界数据 数据 = 易损世界数据.获取(server);
        Map<UUID, Map<UUID, 灾厄标记>> 标记表 = 灾厄标记管理器.获取标记表(server);

        // 并集：标记表目标（可能涨）∪ 易损表已有目标（可能继续跌）
        Set<UUID> 待处理 = new HashSet<>();
        待处理.addAll(标记表.keySet());
        待处理.addAll(数据.获取易损表().keySet());
        if (待处理.isEmpty()) return;

        for (UUID 目标UUID : 待处理) {
            处理单个目标(server, 数据, 目标UUID);
        }
    }

    /**
     * 处理单个目标的易损步进
     */
    private static void 处理单个目标(MinecraftServer server, 易损世界数据 数据, UUID 目标UUID) {
        float 当前 = 数据.获取易损值(目标UUID);
        if (当前 <= 0f) 当前 = 最低倍率; // 无记录时以最低倍率为起点

        float 上限 = 灾厄配置.获取易损上限();

        // 本周期是否应累积：被标记 且 在范围内（取最强标记的贴近度）
        float 贴近度 = 计算目标当前贴近度(server, 目标UUID);
        boolean 应累积 = 贴近度 > 0f;

        float 新值;
        if (应累积) {
            // 越近涨越快：涨量按贴近度走三档叠满秒数曲线
            double 涨量 = 计算每周期涨量(贴近度, 上限);
            新值 = (float) 时间累积工具.累积(当前, 涨量, 上限);
        } else {
            // 无标记/超范围：按退完秒数逐渐衰减到最低
            double 减量 = 计算每周期衰减量(上限);
            新值 = (float) 时间累积工具.衰减(当前, 减量, 最低倍率);
        }

        // 已降到最低 → 移除记录，避免表无限增长
        if (新值 <= 最低倍率) {
            数据.移除(目标UUID);
        } else {
            数据.设置易损值(目标UUID, 新值);
        }
    }

    // ==================== 涨/跌量换算（秒数 → 每周期量） ====================

    /**
     * 按贴近度算"本周期该涨多少易损"
     *
     * <p>步骤：①贴近度经三档叠满秒数折线 → 当前距离下的"叠满要几秒"；
     * ②(上限-最低)/叠满秒数 = 每秒涨幅；③×周期秒数 = 每周期涨量。
     * 越近 → 叠满秒数越小 → 每周期涨得越多。</p>
     */
    private static double 计算每周期涨量(float 贴近度, float 上限) {
        // 三点折线：远端(贴近度0)=远秒数、中(0.5)=中秒数、近(1)=近秒数。越近秒数越小
        double 叠满秒数 = 数学工具.三点折线插值(
                灾厄配置.获取易损叠满秒数_远(),
                灾厄配置.获取易损叠满秒数_中(),
                灾厄配置.获取易损叠满秒数_近(),
                0.5,
                贴近度
        );
        if (叠满秒数 <= 0) return 上限; // 防御：秒数非法时直接拉满
        double 总涨幅 = 上限 - 最低倍率;
        return 总涨幅 / 叠满秒数 * 周期秒数;
    }

    /**
     * 算"本周期该退多少易损"（与距离无关，按固定退完秒数）
     */
    private static double 计算每周期衰减量(float 上限) {
        int 退完秒数 = 灾厄配置.获取易损退完秒数();
        if (退完秒数 <= 0) return 上限; // 防御：秒数非法时一步退到底
        double 总跌幅 = 上限 - 最低倍率;
        return 总跌幅 / 退完秒数 * 周期秒数;
    }

    // ==================== 贴近度查询（易损专用，与调度器同款锚点解析） ====================

    /**
     * 计算目标"此刻"的贴近度（取其所有标记中最贴近者）。无标记/都太远/不在场 → 0。
     *
     * <p>复用与调度器/强度计算一致的"锚点解析 + 贴近度计算"，但本处取的是<b>贴近度</b>
     * （线性原始量），不是经曲线弯折的强度——这正是易损与强度平级、不挂靠的体现。</p>
     */
    private static float 计算目标当前贴近度(MinecraftServer server, UUID 目标UUID) {
        Map<UUID, 灾厄标记> 来源表 = 灾厄标记管理器.获取目标标记(server, 目标UUID);
        if (来源表 == null || 来源表.isEmpty()) return 0f;

        LivingEntity 目标 = 查找目标实体(server, 目标UUID);
        if (目标 == null) return 0f; // 目标不在场，无法算距离 → 视为不累积

        float 最贴近 = 0f;
        for (灾厄标记 标记 : 来源表.values()) {
            Entity 锚点 = 灾厄锚点解析.解析锚点(标记, server);
            float 贴近度 = 灾厄强度计算.计算贴近度(标记, 目标, 锚点);
            if (贴近度 > 最贴近) 最贴近 = 贴近度;
        }
        return 最贴近;
    }

    /**
     * 跨维度按 UUID 查找目标生物（与调度器同款查找）
     */
    private static LivingEntity 查找目标实体(MinecraftServer server, UUID 目标UUID) {
        ServerPlayer 玩家 = server.getPlayerList().getPlayer(目标UUID);
        if (玩家 != null) return 玩家;
        for (ServerLevel level : server.getAllLevels()) {
            Entity 实体 = level.getEntity(目标UUID);
            if (实体 instanceof LivingEntity 生物) {
                return 生物;
            }
        }
        return null;
    }
}
