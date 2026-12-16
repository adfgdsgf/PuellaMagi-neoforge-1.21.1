// 文件路径: src/main/java/com/v2t/puellamagi/system/skill/impl/灾厄标记技能.java

package com.v2t.puellamagi.system.skill.impl;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.system.ability.calamity.灾厄标记管理器;
import com.v2t.puellamagi.system.skill.抽象基类技能;
import com.v2t.puellamagi.util.交互工具;
import com.v2t.puellamagi.util.本地化工具;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 灾厄标记技能（路径D · 使用者主动）
 *
 * 准星标记方式（本技能实现的就是这种）：
 * - 准星指向目标 → 按键
 * - 指向"未被自己标记"的目标 → 打标记
 * - 指向"已被自己标记"的目标 → 取消标记（同键切换）
 *
 * 限制：准星射线命中（需在视线内、有距离限制），属于"方便但受限"的标记方式。
 * （另一种"GUI标记"无视距离、无限制，从灾厄配置界面操作，不在本技能内实现。）
 *
 * 准星标记打的是普通标记（不无视距离）：标记后仍按"目标到使用者的距离"发作。
 * "无视距离发作"只属于幻象标记。
 */
public class 灾厄标记技能 extends 抽象基类技能 {

    public static final String 注册名 = "calamity_mark";

    /** 准星射线最大命中距离（方块）。标记是"指认"动作，给一个略大于交互距离的范围 */
    private static final double 射线最大距离 = 32.0;

    public 灾厄标记技能() {
        super(注册名);
    }

    // ==================== 基础属性 ====================

    @Override
    public 按键类型 获取按键类型() {
        return 按键类型.瞬发;
    }

    /**
     * 回放重演时跳过执行：本技能是"同键切换持久世界状态"（打/取消标记，存于世界数据）。
     * 录制期间打的标记真实保留至今，若预知回放重演这次按键会把它再翻转成"取消"，故声明跳过。
     */
    @Override
    public boolean 回放重演时跳过执行() {
        return true;
    }

    @Override
    public int 获取冷却时间() {
        return 10; // 0.5秒，防误触连点
    }

    @Override
    public boolean 可以使用(Player player) {
        return true;
    }

    // ==================== 执行 ====================

    @Override
    public void 执行(Player player, Level level) {
        if (level.isClientSide) return;

        // 准星射线：命中第一个生物（排除自己；自己由工具内部过滤）
        LivingEntity 目标 = 交互工具.获取准星指向生物(player, 射线最大距离, 生物 -> true);

        if (目标 == null) {
            player.displayClientMessage(本地化工具.消息("calamity_mark_no_target"), true);
            return;
        }

        // 队友保护：目标是队友 且 未开启"标记可挂队友" → 拒绝标记（防误标队友）
        if (是受保护的队友(player, 目标)) {
            player.displayClientMessage(本地化工具.消息("calamity_mark_teammate_blocked"), true);
            return;
        }

        // 同键切换：已被自己标记 → 取消；否则 → 标记（普通标记，不无视距离）
        if (灾厄标记管理器.是否被标记(目标, player)) {
            灾厄标记管理器.清除(目标, player);
            player.displayClientMessage(
                    本地化工具.消息("calamity_mark_removed", 目标.getDisplayName()), true);
            PuellaMagi.LOGGER.debug("灾厄标记取消 - 使用者: {} 目标: {}",
                    player.getName().getString(), 目标.getName().getString());
        } else {
            灾厄标记管理器.标记(目标, player, false);
            player.displayClientMessage(
                    本地化工具.消息("calamity_mark_added", 目标.getDisplayName()), true);
            PuellaMagi.LOGGER.debug("灾厄标记建立 - 使用者: {} 目标: {}",
                    player.getName().getString(), 目标.getName().getString());
        }
    }

    /**
     * 判断目标是否为"受保护的队友"——是队友 且 使用者未开启"标记可挂队友"。
     *
     * <p>差异通过个人设置返回值控制：开关开 → 永不拦截；开关关 → 拦截队友。
     * 非玩家目标不涉及队伍，直接放行。</p>
     */
    private boolean 是受保护的队友(Player player, LivingEntity 目标) {
        if (!(目标 instanceof Player 目标玩家)) return false;
        var server = player.getServer();
        if (server == null) return false;

        boolean 是队友 = com.v2t.puellamagi.system.team.队伍管理器
                .是否同队(server, player.getUUID(), 目标玩家.getUUID());
        if (!是队友) return false;

        // 是队友：开启"可挂队友"则放行，否则拦截
        boolean 允许挂队友 = com.v2t.puellamagi.system.settings.玩家设置管理器
                .获取布尔(player, "calamityMarkTeammate");
        return !允许挂队友;
    }
}
