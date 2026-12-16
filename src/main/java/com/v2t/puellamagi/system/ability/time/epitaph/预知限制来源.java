package com.v2t.puellamagi.system.ability.time.epitaph;

import com.v2t.puellamagi.api.restriction.I限制来源;
import com.v2t.puellamagi.api.restriction.限制类型;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;
import java.util.Set;

/**
 * 预知限制来源
 *
 * Phase 2（复刻中）：当前帧回放架构下本体被纯帧驱动（输入清零、鼠标屏蔽、物理挡掉），
 *   玩家本就无法手动操作，故服务端<b>不再额外限制</b>（复刻限制 = 空集）；改世界的后果由
 *   C2S 闸门拦截、世界状态由帧驱动/快照硬置，不依赖此限制集。
 *
 * Phase 3（时间删除）使用者：本体脱离回放、自由行动 → 仅禁战斗/交互（攻击/技能/交互/破坏），
 *   允许移动视角与"对自己"的操作（吃喝/丢物）。
 *
 * ⚠ 设计变更历史（注意"输入回放"是<b>已弃旧路线</b>，勿误判为现行）：
 *   - 更早旧方案：Phase 2 全锁定 + 服务端帧驱动位置 → 手抖/平移问题。
 *   - 旧·输入回放方案：Phase 2 放行、靠客户端重放输入让 MC 自跑 → 已被"本体纯帧"取代、当前未启用。
 *   - 现行·帧回放：Phase 2 复刻限制为空集（本体纯帧、无手动输入可限），见复刻引擎类头说明。
 */
public class 预知限制来源 implements I限制来源 {

    /**
     * Phase 2: 复刻中 —纯输入回放，不限制任何动作
     *
     * 旧方案：限制攻击/交互/使用物品（帧驱动方块变化）
     * 新方案：全部放行（输入回放 → MC自己处理一切）
     *
     * 客户端按键被回放数据替换（真实键盘被清空）
     * →玩家无法手动操作 → 不需要服务端再限制
     * → 服务端正常处理C2S包 → 动画/音效/背包消耗全正确
     */
    private static final Set<限制类型> 复刻限制 = EnumSet.noneOf(限制类型.class);

    /**
     * Phase 3: 时间删除（使用者自由行动）
     *
     * 自己对自己的操作允许（吃东西/喝药水/丢物品）
     * 自己对外部的操作禁止（放方块/破坏/交互/攻击）
     */
    private static final Set<限制类型> 时间删除限制 = EnumSet.of(
            限制类型.攻击,
            限制类型.释放技能,
            限制类型.交互方块,
            限制类型.交互实体,
            限制类型.破坏方块
    );

    private static final Set<限制类型> 无限制 = EnumSet.noneOf(限制类型.class);

    //==================== 接口实现 ====================

    @Override
    public String 获取来源名称() {
        return "epitaph";
    }

    @Override
    public Set<限制类型> 获取限制(Player player) {
        预知状态管理.阶段 phase = 预知状态管理.获取阶段(player.getUUID());

        return switch (phase) {
            case 待机 -> 无限制;
            case 录制中 -> 无限制;
            case 等待回放 -> 无限制;
            case 复刻中 -> 复刻限制;
            case 时间删除 -> 时间删除限制;
        };
    }
}
