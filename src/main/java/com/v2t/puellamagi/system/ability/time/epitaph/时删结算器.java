package com.v2t.puellamagi.system.ability.time.epitaph;

import com.v2t.puellamagi.core.network.packets.s2c.背包同步包;
import com.v2t.puellamagi.system.replay.recording.录制管理器;
import com.v2t.puellamagi.foundation.world.实体工具;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 时删结算器 — 时间删除结束时撤销使用者造成的一切影响
 *
 * 职责（从复刻引擎抽离，批次5分层重构）：
 * 撤销某个时删使用者在「时删激活帧」之后造成的全部影响，让世界回到"他从未行动过"的状态。
 *
 * 结算顺序（从结果反推，从后往前撤销避免依赖问题）：
 * 1. 回血（撤销伤害）
 * 2. 移除效果
 * 3. 清除方块（使用者放置的）
 * 3.5 恢复方块（使用者破坏的）
 * 4. 恢复容器
 * 5. 清除掉落物（使用者来源的）
 * 6. 清除玩家背包中的标记物品
 * 7. 清除容器内的标记物品
 * 8. 复活被杀实体
 * 9. 清理标记表
 *
 * 与复刻引擎的关系：
 * - 复刻引擎在「结束复刻」时对每个时删玩家调用本结算器
 * - 本类接收会话作为参数，不持有会话注册表
 * - per-player 独立结算（多人时删各自独立）
 */
// ════════════════════════════════════════════════════════════════════
// [越界·待重浇] 部分越界（地基重浇·设计文档第13章）
// ────────────────────────────────────────────────────────────────────
// 本类大部分是正当结算（回血/移效果/复活/清标记物品），但其中"撤销方块/容器"两段
// 是越界纠偏产物——因为方块本不该被时删玩家"放进服务端世界"（方块修正器越界放入），
// 所以这里才不得不"再撤销回去"。一旦方块改为"根本不进服务端世界"，这两段无对象可撤。
//
// 重浇后归宿（§13.7）：
//   · 步骤3 清除方块 / 3.5 恢复方块  → R5 删除（命运方块不再进世界，无需撤销）
//   · 步骤4 恢复容器                → R4 删除（容器随实体帧确定性还原，不靠撤销）
//   · 其余（回血/效果/掉落物/标记物品/复活/清标记）为正当结算，保留
// ════════════════════════════════════════════════════════════════════
public final class 时删结算器 {

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/TimeDeleteSettler");

    private 时删结算器() {}

    /**
     * 时间删除结算
     *
     * @param session 复刻会话
     * @param 使用者   要结算的时删使用者UUID
     */
    public static void 结算(复刻引擎.复刻会话 session, UUID 使用者) {
        ServerLevel level = session.维度;
        影响记录 影响 = session.录制.获取影响();
        影响标记表 标记表 = session.录制.获取标记表();

        // 获取时删激活帧
        预知状态管理.玩家预知状态 state = 预知状态管理.获取状态(使用者);
        int 激活帧 = (state != null) ? state.获取时删激活帧() : 0;
        LOGGER.info("时间删除结算开始：使用者={}, 激活帧={}", 使用者, 激活帧);

        // 1. 回血（撤销使用者造成的伤害）
        List<影响记录.伤害条目> 伤害列表 = 影响.获取来源伤害(使用者, 激活帧);
        for (影响记录.伤害条目 entry : 伤害列表) {
            Entity target = 实体工具.按UUID查找实体(level, entry.被攻击者);
            if (target instanceof LivingEntity living) {
                living.heal(entry.伤害量);
                LOGGER.debug("结算回血：{} +{}", entry.被攻击者, entry.伤害量);
            }
        }

        // 2. 移除效果（撤销使用者施加的效果）
        List<影响记录.效果条目> 效果列表 = 影响.获取来源效果(使用者, 激活帧);
        for (影响记录.效果条目 entry : 效果列表) {
            Entity target = 实体工具.按UUID查找实体(level, entry.目标);
            if (target instanceof LivingEntity living) {
                net.minecraft.world.effect.MobEffect effect =
                        net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT
                                .get(net.minecraft.resources.ResourceLocation.parse(entry.效果ID));
                if (effect != null) {
                    living.removeEffect(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect));
                    // 恢复到施加效果时的血量（处理debuff持续伤害）
                    if (living.getHealth() < entry.施加时血量) {
                        living.setHealth(entry.施加时血量);
                    }
                    LOGGER.debug("结算移除效果：{} 移除{}, 血量恢复到{}",
                            entry.目标, entry.效果ID, entry.施加时血量);
                }
            }
        }

        // R5 已落地：时删玩家的命运方块<b>从不写入世界本体</b>（只记命运覆盖表、发假包给命运线观察者），
        //   故世界本体从未被命运方块污染 → <b>无方块可撤、无对象需恢复</b>，原步骤3/3.5整段删除。
        //   这也根除了旧"撤销只盯放置/破坏、漏副作用(草变泥土)"的死角——本体压根没发生这些变化。
        //   方块标记表不再用于方块撤销（仍用于掉落物/物品传染标记，见下），此处无需清理方块标记。

        // [越界·待重浇 R4] 步骤4"恢复容器"：容器内容本应随实体帧确定性还原，
        //   现因方块实体修正越界改了容器，这里才需撤销。R4 容器归世界状态层后删除。
        // 4. 恢复容器（方块实体变化帧来源=使用者且tick>=激活帧）
        for (方块实体变化帧 change : session.录制.获取方块实体变化列表()) {
            if (change.获取触发者UUID() == null) continue;
            if (!change.获取触发者UUID().equals(使用者)) continue;
            if (change.获取tick序号() < 激活帧) continue;

            BlockPos pos = change.获取位置();
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(pos);
            if (be != null) {
                be.loadWithComponents(change.获取旧NBT(), be.getLevel().registryAccess());
                be.setChanged();
                LOGGER.debug("结算恢复容器：{}", pos);
            }
        }

        // 5. 清除掉落物（范围内标记=使用者的）
        double range = 录制管理器.获取录制范围();
        net.minecraft.world.phys.AABB box = net.minecraft.world.phys.AABB.ofSize(
                session.录制.获取录制中心(), range * 2, range * 2, range * 2);
        List<Entity> 待删除掉落物 = new ArrayList<>();
        for (Entity entity : level.getEntities((Entity) null, box,
                e -> e instanceof net.minecraft.world.entity.item.ItemEntity)) {
            // 检查掉落物标记
            if (标记表.掉落物有标记(entity.getId())) {
                UUID 来源 = 标记表.获取掉落物来源(entity.getId());
                if (来源 != null && 来源.equals(使用者)) {
                    待删除掉落物.add(entity);
                }
            }
            // 检查物品NBT标记
            net.minecraft.world.entity.item.ItemEntity itemEntity =
                    (net.minecraft.world.entity.item.ItemEntity) entity;
            if (影响标记表.物品来自(itemEntity.getItem(), 使用者)) {
                待删除掉落物.add(entity);
            }
        }
        for (Entity entity : 待删除掉落物) {
            entity.discard();
        }
        if (!待删除掉落物.isEmpty()) {
            LOGGER.debug("结算清除掉落物：{}个", 待删除掉落物.size());
        }

        // 6. 清除玩家背包中标记=使用者的物品
        for (ServerPlayer player : level.players()) {
            boolean 有清除 = false;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                net.minecraft.world.item.ItemStack stack = player.getInventory().getItem(i);
                if (影响标记表.物品来自(stack, 使用者)) {
                    player.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                    有清除 = true;
                }
            }
            if (有清除) {
                网络工具.发送给玩家(player, 背包同步包.从玩家构建(player));
                LOGGER.debug("结算清除玩家 {} 背包中的标记物品", player.getName().getString());
            }
        }

        // 7. 清除容器内标记=使用者的物品
        int minChunkX = (int) Math.floor(session.录制.获取录制中心().x - range) >> 4;
        int maxChunkX = (int) Math.floor(session.录制.获取录制中心().x + range) >> 4;
        int minChunkZ = (int) Math.floor(session.录制.获取录制中心().z - range) >> 4;
        int maxChunkZ = (int) Math.floor(session.录制.获取录制中心().z + range) >> 4;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                var chunk = level.getChunk(cx, cz);
                for (var entry : chunk.getBlockEntities().entrySet()) {
                    net.minecraft.world.level.block.entity.BlockEntity be = entry.getValue();
                    if (be instanceof net.minecraft.world.Container container) {
                        for (int i = 0; i < container.getContainerSize(); i++) {
                            net.minecraft.world.item.ItemStack stack = container.getItem(i);
                            if (影响标记表.物品来自(stack, 使用者)) {
                                container.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                            }
                        }
                        be.setChanged();
                    }
                }
            }
        }

        // 8. 复活被杀实体
        List<影响记录.击杀条目> 击杀列表 = 影响.获取来源击杀(使用者, 激活帧);
        for (影响记录.击杀条目 entry : 击杀列表) {
            // 从世界快照恢复实体
            CompoundTag entityNBT = session.录制.获取起点快照().获取实体NBT(entry.被杀者);
            if (entityNBT != null) {
                Entity restored = net.minecraft.world.entity.EntityType.loadEntityRecursive(
                        entityNBT, level, e -> {
                            e.moveTo(e.getX(), e.getY(), e.getZ());
                            return e;
                        });
                if (restored != null) {
                    level.addFreshEntity(restored);
                    LOGGER.debug("结算复活实体：{}", entry.被杀者);
                }
            }
        }

        // 9. 清理标记表
        标记表.清除全部();
        影响.清除全部();
        // 方块不再由结算撤销（R5：命运方块不进世界本体），故日志不含方块项。
        LOGGER.info("时间删除结算完成：回血{}条, 效果{}条, 击杀{}条",
                伤害列表.size(), 效果列表.size(), 击杀列表.size());
    }
}
