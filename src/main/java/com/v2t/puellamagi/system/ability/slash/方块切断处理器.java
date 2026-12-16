// 文件路径: src/main/java/com/v2t/puellamagi/system/slash/方块切断处理器.java

package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.PuellaMagi;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 方块切断处理器
 *
 * 职责：
 * - 接收扇面检测器返回的方块位置列表
 * - 检查方块是否可破坏
 * - 执行方块破坏
 * - 保护玩家脚下的方块
 * - 掉落物聚集生成（避免大量掉落物实体同时出现导致卡顿）
 */
public final class 方块切断处理器 {
    private 方块切断处理器() {}

    /**
     * 处理方块切断
     *
     * 掉落物聚集策略：不逐个方块生成掉落物
     * 而是收集所有掉落物品，在斩击路径前方统一生成少量掉落物实体
     *
     * @param level 服务端世界
     * @param player 发起斩击的玩家
     * @param 方块位置集合 扇面检测器返回的方块位置（已去重）
     * @param 起点 斩击起点
     */
    public static void 处理(ServerLevel level, ServerPlayer player,
                            Set<BlockPos> 方块位置集合,
                            Vec3 起点) {
        BlockPos 玩家脚下 = player.blockPosition();

        // 收集所有掉落物品
        List<ItemStack> 掉落物列表 = new ArrayList<>();
        int 破坏数量 = 0;

        for (BlockPos pos : 方块位置集合) {
            // 保护玩家脚下±1格
            if (pos.equals(玩家脚下) || pos.equals(玩家脚下.above()) || pos.equals(玩家脚下.below())) {
                continue;
            }

            if (快速移除并收集(level, player, pos, 掉落物列表)) {
                破坏数量++;
            }
        }

        // 聚集生成掉落物
        if (!掉落物列表.isEmpty()) {
            生成聚集掉落物(level, player, 起点, 掉落物列表);
        }

        if (破坏数量 > 0) {
            PuellaMagi.LOGGER.debug("斩击切断方块：玩家={}, 数量={}, 掉落物种类={}",
                    player.getName().getString(), 破坏数量, 掉落物列表.size());
        }
    }

    /**
     * 快速移除方块并收集掉落物（不立即生成ItemEntity）
     *
     * 使用 Block.getDrops 收集掉落物品列表
     * 然后 setBlock 设为空气
     */
    private static boolean 快速移除并收集(ServerLevel level, ServerPlayer player,
                                           BlockPos pos, List<ItemStack> 掉落物列表) {
        if (!level.isLoaded(pos)) return false;

        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;
        if (!是否可切断(state)) return false;

        try {
            // 不生成掉落物——斩击破坏纯粹是破坏性的
            // 未来的精确解技能会有专门的采矿模式
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            return true;
        } catch (Exception e) {
            PuellaMagi.LOGGER.warn("斩击破坏方块异常: pos={}", pos, e);
            return false;
        }
    }

    /**
     * 聚集生成掉落物
     *
     * 将所有物品合并同类后，在玩家前方5格处生成少量掉落物实体
     * 大幅减少掉落物实体数量
     */
    private static void 生成聚集掉落物(ServerLevel level, ServerPlayer player,
                                         Vec3 起点, List<ItemStack> 掉落物列表) {
        // 掉落位置：玩家前方5格
        Vec3 掉落位置 = 起点.add(player.getLookAngle().scale(5));

        // 合并同类物品
        List<ItemStack> 合并列表 = 合并物品(掉落物列表);

        // 生成掉落物实体
        for (ItemStack stack : 合并列表) {
            if (stack.isEmpty()) continue;
            ItemEntity entity = new ItemEntity(level,
                    掉落位置.x, 掉落位置.y, 掉落位置.z,
                    stack);
            entity.setDefaultPickUpDelay();
            level.addFreshEntity(entity);
        }
    }

    /**
     * 合并同类物品，减少掉落物实体数量
     */
    private static List<ItemStack> 合并物品(List<ItemStack> 原始列表) {
        List<ItemStack> 结果 = new ArrayList<>();

        for (ItemStack 新物品 : 原始列表) {
            if (新物品.isEmpty()) continue;

            boolean 已合并 = false;
            for (ItemStack 已有 : 结果) {
                if (ItemStack.isSameItemSameComponents(已有, 新物品)
                        && 已有.getCount() + 新物品.getCount() <= 已有.getMaxStackSize()) {
                    已有.grow(新物品.getCount());
                    已合并 = true;
                    break;
                }
            }

            if (!已合并) {
                结果.add(新物品.copy());
            }
        }

        return 结果;
    }

    /**
     * 检查方块是否可被斩击切断
     */
    private static boolean 是否可切断(BlockState state) {
        return state.getDestroySpeed(null, BlockPos.ZERO) >= 0;
    }
}
