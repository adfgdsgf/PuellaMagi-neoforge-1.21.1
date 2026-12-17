// 文件路径: src/main/java/com/v2t/puellamagi/client/蓄力状态管理.java

package com.v2t.puellamagi.client;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.api.restriction.限制类型;
import com.v2t.puellamagi.system.restriction.行动限制管理器;
import com.v2t.puellamagi.system.skill.技能注册表;
import com.v2t.puellamagi.system.skill.技能槽位数据;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/**
 * 客户端蓄力状态管理
 *
 * 职责：
 * - 蓄力进度追踪
 * -淡出效果管理
 * - 技能开启状态查询
 *
 * 纯客户端运行时状态，不持久化
 */
public final class 蓄力状态管理 {
    private 蓄力状态管理() {}

    // ==================== 蓄力状态 ====================

    private static int 蓄力槽位索引 = -1;
    private static long 蓄力开始时间 = 0;
    private static int 蓄力总时长 = 0;
    private static boolean 蓄满自动释放 = true;

    // ==================== 淡出状态 ====================

    private static int 淡出槽位索引 = -1;
    private static long 淡出开始时间 = 0;
    private static final long 淡出持续毫秒 = 150;

    // ==================== 蓄力控制 ====================

    /**
     * 尝试开始蓄力（根据技能类型自动判断）
     *
     * @param player 玩家
     * @param slotIndex 槽位索引
     * @return 是否成功开始蓄力
     */
    public static boolean 尝试开始蓄力(Player player, int slotIndex) {
        // ===== 新增：检查行动限制 =====
        // 假死/灵魂视角等状态下不能开始蓄力
        if (行动限制管理器.是否被限制(player, 限制类型.释放技能)) {
            return false;
        }
        // ===== 新增结束 =====

        var skillInfo = 获取槽位技能信息(player, slotIndex);
        if (skillInfo.isEmpty()) {
            return false;
        }

        I技能 skill = skillInfo.get();

        // 支持开关状态的技能：已开启时按下是关闭，不开始蓄力
        // 走 槽位技能是否开启（读同步缓存），不直接问技能——技能的开启状态是服务端权威，
        // 客户端直接问会在客机上恒得 false → 已开启时误显示蓄力条
        if (槽位技能是否开启(player, slotIndex)) {
            return false;
        }

        // 只有支持蓄力的技能需要显示蓄力进度
        if (!skill.支持蓄力()) {
            return false;
        }

        // 获取实际蓄力时间（考虑创造模式等）
        int duration = skill.获取实际蓄力时间(player);
        if (duration <= 0) {
            return false;
        }

        开始蓄力(slotIndex, duration, skill.蓄满自动释放());
        return true;
    }

    /**
     * 开始蓄力（内部方法）
     */
    private static void 开始蓄力(int slotIndex, int durationTicks, boolean autoRelease) {
        蓄力槽位索引 = slotIndex;
        蓄力总时长 = durationTicks;
        蓄力开始时间 = System.currentTimeMillis();
        蓄满自动释放 = autoRelease;
        淡出槽位索引 = -1;
    }

    /**
     * 结束蓄力（进入淡出状态）
     */
    public static void 结束蓄力() {
        if (蓄力槽位索引 >= 0) {
            // 只有蓄满才进入淡出状态（显示完成效果）
            if (计算当前进度() >= 1.0f) {
                淡出槽位索引 = 蓄力槽位索引;
                淡出开始时间 = System.currentTimeMillis();
            }
        }
        蓄力槽位索引 = -1;
        蓄力总时长 = 0;
        蓄力开始时间 = 0;
        蓄满自动释放 = true;
    }

    /**
     * 计算当前蓄力进度（内部方法，不触发自动释放）
     */
    private static float 计算当前进度() {
        if (蓄力槽位索引 < 0|| 蓄力总时长 <= 0) {
            return 0f;
        }
        long elapsed = System.currentTimeMillis() - 蓄力开始时间;
        float elapsedTicks = elapsed / 50f;
        return Math.min(1.0f, elapsedTicks / 蓄力总时长);
    }

    /**
     * 结束指定槽位的蓄力
     */
    public static void 结束槽位蓄力(int slotIndex) {
        if (蓄力槽位索引 == slotIndex) {
            结束蓄力();
        }
    }

    /**
     * 清除所有蓄力状态（切换界面、解除变身时调用）
     */
    public static void 清除所有状态() {
        蓄力槽位索引 = -1;
        蓄力总时长 = 0;
        蓄力开始时间 = 0;
        蓄满自动释放 = true;淡出槽位索引 = -1;
        淡出开始时间 = 0;
    }

    // ==================== 状态查询 ====================

    /**
     * 获取当前显示蓄力条的槽位索引
     * @return 槽位索引，-1表示无
     */
    public static int 获取蓄力槽位() {
        获取蓄力进度();

        if (蓄力槽位索引 >= 0) {
            return 蓄力槽位索引;
        }

        if (淡出槽位索引 >= 0) {
            long elapsed = System.currentTimeMillis() - 淡出开始时间;
            if (elapsed < 淡出持续毫秒) {
                return 淡出槽位索引;
            } else {
                淡出槽位索引 = -1;
            }
        }

        return -1;
    }

    /**
     * 获取蓄力进度
     * @return 0.0~1.0，0表示刚开始，1表示蓄满
     */
    public static float 获取蓄力进度() {
        if (蓄力槽位索引 >= 0 && 蓄力总时长 > 0) {
            long elapsed = System.currentTimeMillis() - 蓄力开始时间;
            float elapsedTicks = elapsed / 50f;
            float progress = elapsedTicks / 蓄力总时长;

            if (progress >= 1.0f) {
                if (蓄满自动释放) {
                    结束蓄力();
                    return 1.0f;
                } else {
                    return 1.0f;
                }
            }

            return progress;
        }

        if (淡出槽位索引 >= 0) {
            long elapsed = System.currentTimeMillis() - 淡出开始时间;
            if (elapsed < 淡出持续毫秒) {
                return 1.0f;
            }
        }

        return 0f;
    }

    /**
     * 是否正在蓄力（不包括淡出）
     */
    public static boolean 是否正在蓄力() {
        return 蓄力槽位索引 >= 0;
    }

    // ==================== 技能状态查询 ====================

    /**
     * 检查槽位技能是否处于开启状态（切换类技能）
     *
     * <p><b>客户端唯一读出口</b>：技能的"是否开启"是<b>服务端权威状态</b>
     * （时停管理器 / 预知状态管理 / 技能自有静态表）。客户端<b>禁止</b>直接调
     * {@code I技能.是否开启()}——那读的是客户端那份永远空着的副本，在客机上恒 false，
     * 正是"客机技能栏金色边框不亮"的根因（主机因客户端与服务端同 JVM 恰好读到服务端表，掩盖了问题）。
     * 状态由 {@link com.v2t.puellamagi.core.network.packets.s2c.技能开启状态同步包} 同步到
     * {@link 客户端技能开启缓存}，此处只查缓存。</p>
     */
    public static boolean 槽位技能是否开启(Player player, int slotIndex) {
        var skillInfo = 获取槽位技能信息(player, slotIndex);
        if (skillInfo.isEmpty()) {
            return false;
        }

        return 技能是否开启(player, skillInfo.get());
    }

    public static boolean 技能是否开启(Player player, I技能 skill) {
        // 只有支持开关状态的技能才有"开启"概念
        if (!skill.支持开关状态()) {
            return false;
        }

        return 客户端技能开启缓存.是否开启(player.getUUID(), skill.获取ID());
    }

    /**
     * 获取槽位技能ID
     */
    public static Optional<ResourceLocation> 获取槽位技能ID(Player player, int slotIndex) {
        return 玩家能力.获取技能能力(player).flatMap(cap -> {
            var preset = cap.获取当前预设();
            if (slotIndex < preset.获取槽位数量()) {
                技能槽位数据 slotData = preset.获取槽位(slotIndex);
                if (slotData != null && !slotData.是否为空()) {
                    return Optional.ofNullable(slotData.获取技能ID());
                }
            }
            return Optional.empty();
        });
    }

    // ==================== 内部工具方法 ====================

    public static Optional<I技能> 获取槽位技能信息(Player player, int slotIndex) {
        return 玩家能力.获取技能能力(player).flatMap(cap -> {
            var preset = cap.获取当前预设();
            if (slotIndex < preset.获取槽位数量()) {
                技能槽位数据 slotData = preset.获取槽位(slotIndex);
                if (slotData != null && !slotData.是否为空()) {
                    return 技能注册表.创建实例(slotData.获取技能ID());
                }
            }
            return Optional.empty();
        });
    }
}
