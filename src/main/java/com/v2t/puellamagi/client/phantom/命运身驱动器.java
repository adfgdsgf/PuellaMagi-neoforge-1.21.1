package com.v2t.puellamagi.client.phantom;

import com.v2t.puellamagi.client.clone.分身实体;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 命运身驱动器 —— 真实线观察者眼中"时删者命运身"的生命周期管理
 *
 * <h3>职责边界</h3>
 * <p>只管<b>载体的生死与身份识别</b>：按 {@link 客户端命运虚影缓存} 里有哪些时删者，
 * 在客户端世界生成/回收对应的半透明假玩家。逐帧状态披挂<b>不在本类</b>——
 * 由 {@code EpitaphReplayClientLevelMixin} 的命运身分支复用
 * {@code 实体帧数据.驱动分身平滑} 完成（与 AI 分身同一条平滑管线，不重复造）。</p>
 *
 * <h3>与 {@code 分身驱动器} 的区别（为什么不复用它）</h3>
 * <ul>
 *   <li>分身驱动器只持一个分身、且会<b>接管相机</b>（它是"本体解放"方案的一部分）。</li>
 *   <li>命运身要<b>多个</b>（多人时删每人一具）、且<b>绝不碰相机</b>——时删者的镜头必须
 *       牢牢跟着真实的自己；看命运身是"在旁边看戏"，不是"变成它"。</li>
 *   <li>载体类复用同一个 {@link 分身实体}（开虚影模式），仅生命周期策略不同。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class 命运身驱动器 {

    /**
     * 命运身实体网络ID起始值（向下递减分配）。
     * 与 分身驱动器 的 -8889、渲染验证的 -8888 明确错开，防两套假玩家互相覆盖。
     */
    private static final int 命运身ID起始 = -8900;

    /** 时删者UUID → 他的命运身载体 */
    private static final Map<UUID, 分身实体> 命运身表 = new HashMap<>();

    /** 时删者UUID → 分配给其命运身的实体网络ID（移除时精确清理） */
    private static final Map<UUID, Integer> 实体ID表 = new HashMap<>();

    private 命运身驱动器() {}

    // ==================== 生命周期 ====================

    /**
     * 按缓存内容同步命运身集合：缺的补、多的删。每 tick 调用，内部幂等。
     *
     * <p>时删者的真实身仍由原生管线正常渲染，不受影响；命运身是<b>额外</b>的一具。</p>
     */
    public static void 同步命运身集合() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            清除全部();
            return;
        }

        Set<UUID> 需要的 = 客户端命运虚影缓存.获取命运身UUID集合();

        // 多余的先删（时删者退出时删 / 回放结束）
        List<UUID> 待移除 = new ArrayList<>();
        for (UUID 已有 : 命运身表.keySet()) {
            if (!需要的.contains(已有)) {
                待移除.add(已有);
            }
        }
        for (UUID uuid : 待移除) {
            移除命运身(level, uuid);
        }

        // 缺的补上
        for (UUID uuid : 需要的) {
            确保命运身(level, uuid);
        }
    }

    /**
     * 确保某时删者的命运身存在（幂等）
     *
     * @param level      客户端世界
     * @param 时删者UUID 外观/装备来源玩家；其真实身尚未进入客户端世界时本帧跳过、下帧重试
     */
    private static void 确保命运身(ClientLevel level, UUID 时删者UUID) {
        分身实体 已有 = 命运身表.get(时删者UUID);
        if (已有 != null && !已有.isRemoved()) {
            return;
        }

        Player 源 = level.getPlayerByUUID(时删者UUID);
        if (!(源 instanceof AbstractClientPlayer 源玩家)) {
            return;
        }

        分身实体 命运身 = 分身实体.创建镜像(源玩家, level);
        命运身.设为虚影();

        // 装备照搬、不做任何清空（创建镜像 已复制全部槽位）。
        //
        // 历史：这里曾主动清空盔甲槽。那是"靠报告隐身拿半透明"的旧方案的补丁——
        // 那条路径只让基础模型吃 alpha，盔甲层必然不透明，会漂在半透明身体上，
        // 只能靠脱掉来遮丑。新方案在渲染入口统一换缓冲，盔甲与任何 mod 部件都能半透明，
        // 该补丁失去前提且效果相反（盔甲凭空消失），故随旧方案一并删除。

        int 实体ID = 分配实体ID(时删者UUID);
        命运身.setId(实体ID);
        level.addEntity(命运身);

        命运身表.put(时删者UUID, 命运身);
        实体ID表.put(时删者UUID, 实体ID);
    }

    /**
     * 为某时删者分配稳定的实体网络ID（同一玩家复用同一个，避免频繁换ID导致渲染状态重置）
     */
    private static int 分配实体ID(UUID 时删者UUID) {
        Integer 已分配 = 实体ID表.get(时删者UUID);
        if (已分配 != null) {
            return 已分配;
        }
        // 按当前已分配数量向下取槽位，多人时删各占一个
        return 命运身ID起始 - 实体ID表.size();
    }

    private static void 移除命运身(ClientLevel level, UUID 时删者UUID) {
        Integer 实体ID = 实体ID表.remove(时删者UUID);
        if (实体ID != null) {
            level.removeEntity(实体ID, Entity.RemovalReason.DISCARDED);
        }
        命运身表.remove(时删者UUID);
    }

    /**
     * 清除全部命运身（回放结束 / 断开连接 / 世界卸载）
     */
    public static void 清除全部() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            for (Integer 实体ID : 实体ID表.values()) {
                level.removeEntity(实体ID, Entity.RemovalReason.DISCARDED);
            }
        }
        命运身表.clear();
        实体ID表.clear();
    }

    // ==================== 身份识别（供客户端Level帧驱动分支用） ====================

    /**
     * 该实体是否是某个命运身载体
     */
    public static boolean 是否是命运身(Entity entity) {
        if (命运身表.isEmpty()) {
            return false;
        }
        for (分身实体 命运身 : 命运身表.values()) {
            if (命运身 == entity) {
                return true;
            }
        }
        return false;
    }

    /**
     * 该命运身镜像的是哪个时删者（用于到虚影缓存里取命运帧）
     *
     * @return 时删者UUID；传入的不是命运身时返回 null
     */
    @Nullable
    public static UUID 获取镜像时删者UUID(Entity entity) {
        for (Map.Entry<UUID, 分身实体> entry : 命运身表.entrySet()) {
            if (entry.getValue() == entity) {
                return entry.getKey();
            }
        }
        return null;
    }
}
