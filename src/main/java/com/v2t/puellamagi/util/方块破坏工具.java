// 文件路径: src/main/java/com/v2t/puellamagi/util/方块破坏工具.java

package com.v2t.puellamagi.util;

import com.v2t.puellamagi.core.config.通用配置;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;

/**
 * 方块破坏工具（通用 · 静态）
 *
 * 全模组"破坏世界方块"的唯一执行入口。封装两件事：
 * <ol>
 *     <li><b>权限闸门</b>：统一执行"全局总闸 AND 能力自身开关"的两层判定，
 *         任何能力都不必各写一遍判断，杜绝硬编码散落。</li>
 *     <li><b>常用破坏形状</b>：竖直路径破坏、碗状坑破坏等可复用的几何破坏。</li>
 * </ol>
 *
 * 设计为静态无业务数值工具：它只负责"按给定形状破坏"，具体破坏哪、什么形状的尺寸
 * 由调用方传入，工具不持有任何能力专属常量。
 */
public final class 方块破坏工具 {

    private 方块破坏工具() {}

    // ==================== 权限闸门 ====================

    /**
     * 两层判定：是否允许本次破坏
     *
     * <p>最终是否破坏 = 全局总闸（{@link 通用配置#是否允许破坏方块}） AND 能力自身开关。
     * 任何"会破坏方块"的能力，都应在执行破坏前调用本方法，把自己的开关值传进来，
     * 由本方法统一与全局总闸做 AND。新增破坏型能力无需重复实现该逻辑。</p>
     *
     * @param 能力自身破坏开关 该能力自己的"是否破坏方块"配置值
     * @return true 表示本次允许破坏
     */
    public static boolean 是否允许破坏(boolean 能力自身破坏开关) {
        return 通用配置.是否允许破坏方块() && 能力自身破坏开关;
    }

    /** 外力造成的环境破坏。沿用玩家权限、保护事件和实际撞击的方块状态，不消耗手中无关的工具。 */
    public static boolean 撞碎(ServerPlayer owner, BlockPos pos, BlockState state, boolean enabled) {
        return 能力破坏(owner, pos, state, enabled, true);
    }

    public static boolean 能力破坏(ServerPlayer owner, BlockPos pos, BlockState state, boolean enabled, boolean drops) {
        var level = owner.serverLevel();
        if (!是否允许破坏(enabled) || !owner.isAlive() || owner.isSpectator() || !owner.mayBuild()
                || !level.hasChunkAt(pos) || !level.mayInteract(owner, pos) || !level.getWorldBorder().isWithinBounds(pos)
                || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || level.getBlockState(pos) != state)
            return false;
        var event = CommonHooks.fireBlockBreak(level, owner.gameMode.getGameModeForPlayer(), owner, pos, state);
        return !event.isCanceled() && level.getBlockState(pos) == state && level.destroyBlock(pos, drops, owner);
    }

    // ==================== 破坏形状 ====================

    /**
     * 破坏一条竖直路径上的方块（用于穿墙坠物的"沿途破坏"）
     *
     * <p>破坏从 起始Y 到 结束Y（含两端）、固定 x/z 列上的所有方块。
     * 起止顺序不限，内部自动取较小/较大值遍历。</p>
     *
     * @param level  服务端维度
     * @param x      列的 X 坐标
     * @param z      列的 Z 坐标
     * @param 起始Y  路径一端的 Y
     * @param 结束Y  路径另一端的 Y
     */
    public static void 破坏竖直路径(ServerLevel level, int x, int z, int 起始Y, int 结束Y) {
        int 低 = Math.min(起始Y, 结束Y);
        int 高 = Math.max(起始Y, 结束Y);
        for (int y = 低; y <= 高; y++) {
            破坏单个方块(level, x, y, z);
        }
    }

    /**
     * 破坏一个碗状坑（落点弹坑：碗口在地表、上宽下窄、每层为圆盘）
     *
     * <p>以 碗口中心（落点那层）为最上层、向<b>下</b>逐层收窄，形成"地表开口大、越往下越尖"的弹坑。
     * 每层不是方块方阵而是<b>圆盘</b>（按到中心的水平距离裁掉四角），坑看起来更圆润自然。
     * 例如半径序列 {2,1,0} 会得到：碗口层 半径2圆盘（约5×5去四角）、下一层 半径1圆盘（3×3）、
     * 最底层 1×1（半径0）。这符合"铁砧砸地、接触面最大、往下收窄"的直觉。</p>
     *
     * <p>层数与各层半径完全由调用方通过 各层半径 数组决定（索引0=碗口/最上层），工具不写死形状，
     * 便于不同灾厄/能力复用（陨石坑可给更大半径、轻击可只给一层）。</p>
     *
     * @param level     服务端维度
     * @param 碗口中心  碗坑最上层（落点）的中心方块坐标
     * @param 各层半径  从碗口（最上层）到最底层每一层的水平半径（索引0=碗口层）。
     *                  半径 r 表示该层破坏"到中心距离 ≤ r+0.5 的圆盘"。
     */
    public static void 破坏碗状坑(ServerLevel level, BlockPos 碗口中心, int[] 各层半径) {
        if (各层半径 == null) return;
        int 中心x = 碗口中心.getX();
        int 碗口Y = 碗口中心.getY();
        int 中心z = 碗口中心.getZ();

        for (int 层 = 0; 层 < 各层半径.length; 层++) {
            int 半径 = Math.max(0, 各层半径[层]);
            int y = 碗口Y - 层; // 逐层向下收窄（碗口在上）
            // 圆盘阈值：到中心的水平距离平方 ≤ (半径+0.5)² 才破坏。
            // +0.5 让圆盘更饱满（半径2 时裁掉四角、其余保留 → 偏圆而非方形）
            double 阈值平方 = (半径 + 0.5) * (半径 + 0.5);
            for (int dx = -半径; dx <= 半径; dx++) {
                for (int dz = -半径; dz <= 半径; dz++) {
                    if (dx * dx + dz * dz > 阈值平方) continue; // 圆外的角，跳过
                    破坏单个方块(level, 中心x + dx, y, 中心z + dz);
                }
            }
        }
    }

    // ==================== 底层操作 ====================

    /**
     * 破坏单个方块（带掉落物），跳过空气与基岩等不可破坏方块
     *
     * <p>用 destroyBlock(pos, true) 让被破坏方块正常掉落，观感与玩家挖掘一致。
     * 对破坏强度 < 0 的方块（基岩、屏障等）跳过，避免越权破坏世界边界。</p>
     */
    private static void 破坏单个方块(ServerLevel level, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        var state = level.getBlockState(pos);
        if (state.isAir()) return;
        // 破坏强度 < 0 视为不可破坏（基岩等）
        if (state.getDestroySpeed(level, pos) < 0) return;
        level.destroyBlock(pos, true);
    }
}
