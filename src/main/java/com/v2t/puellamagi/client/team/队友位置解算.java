// 文件路径: src/main/java/com/v2t/puellamagi/client/team/队友位置解算.java

package com.v2t.puellamagi.client.team;

import com.v2t.puellamagi.client.客户端队伍缓存;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 队友绘制位置解算（客户端 · 每渲染帧）
 *
 * <h2>解决什么</h2>
 * 队友位置由服务端<b>按 tick 间隔</b>同步（离散点），而 HUD 是<b>按帧</b>绘制。直接拿同步包坐标画，
 * 头像就会"每收到一个包跳一次"——间隔越大越像卡帧。本类把"离散同步点"换算成"每帧连续位置"，
 * 让 HUD 只管画、不关心数据是怎么来的（HUD 与同步频率解耦：以后调间隔也不用改 HUD）。
 *
 * <h2>两条来源，按精度优先</h2>
 * <ol>
 *     <li><b>客户端有该玩家实体</b>（近处队友，含被墙挡住的）→ 直接用实体的原版插值位置
 *         {@code getX(partialTick)}。这是客户端本地每帧推进的真值，天然丝滑，且比同步包更新。
 *         头像最常见的场景正是"近处被遮挡"，故这条覆盖了绝大多数显示情形。</li>
 *     <li><b>客户端没有该实体</b>（超出渲染距离/区块未加载）→ 只能吃同步包，用
 *         {@link 平滑坐标} 每帧朝最新同步点逼近，把离散跳变摊平成连续移动。</li>
 * </ol>
 *
 * <h2>为何不复用 {@code 平滑追逐值}</h2>
 * 该类是 float 且带"回放贴合世代"语义：世界坐标可达数百万，float 精度不足会抖；且此处无回放瞬跳
 * 概念，需要的是"位移过大即贴合"（传送/维度切换）。语义不同，故内置一个极小的 double 版实现。
 */
public final class 队友位置解算 {

    private 队友位置解算() {}

    /** 无实体可用时，同步点的每帧逼近系数（越大越跟手、越小越顺滑） */
    private static final double 平滑系数 = 0.30;

    /** 位移超过该格数视为传送/瞬移，直接贴合，避免出现"横穿地图的拖影" */
    private static final double 贴合阈值 = 8.0;

    /** 平滑状态缓存：UUID → 平滑坐标（仅"无实体"的远处队友才会用到） */
    private static final Map<UUID, 平滑坐标> 平滑表 = new HashMap<>();

    /**
     * 本帧可绘制位置（已是连续位置，HUD 直接用）
     *
     * @param uuid 队友UUID
     * @param 维度 队友所在维度（服务端权威，用于维度过滤）
     * @param x    本帧世界坐标X
     * @param y    本帧世界坐标Y（眼睛高度）
     * @param z    本帧世界坐标Z
     */
    public record 位置(UUID uuid, ResourceLocation 维度, double x, double y, double z) {}

    /**
     * 解算全部队友的本帧位置。
     *
     * @param mc          客户端实例（取世界中的队友实体）
     * @param 原始         服务端同步来的离散位置表
     * @param partialTick 本帧渲染部分刻（走实体路径时用于原版插值）
     * @return 每个队友的本帧连续位置
     */
    public static List<位置> 解算全部(Minecraft mc,
                                     Map<UUID, 客户端队伍缓存.队友位置> 原始,
                                     float partialTick) {
        List<位置> 结果 = new ArrayList<>(原始.size());

        for (Map.Entry<UUID, 客户端队伍缓存.队友位置> 项 : 原始.entrySet()) {
            UUID uuid = 项.getKey();
            客户端队伍缓存.队友位置 同步点 = 项.getValue();

            Player 实体 = (mc.level == null) ? null : mc.level.getPlayerByUUID(uuid);
            if (实体 != null) {
                // 有实体：用本地每帧插值位置（最实时、最平滑），并丢弃平滑状态
                // —— 下次该队友再走出渲染范围时从最新同步点重新贴合，不会拖着一段过期轨迹回来。
                平滑表.remove(uuid);
                结果.add(new 位置(uuid, 同步点.dimension(),
                        实体.getX(partialTick),
                        实体.getY(partialTick) + 实体.getEyeHeight(),
                        实体.getZ(partialTick)));
                continue;
            }

            // 无实体：每帧朝最新同步点逼近，摊平离散跳变
            平滑坐标 平滑 = 平滑表.computeIfAbsent(uuid, k -> new 平滑坐标());
            平滑.逼近(同步点.x(), 同步点.y(), 同步点.z());
            结果.add(new 位置(uuid, 同步点.dimension(), 平滑.x, 平滑.y, 平滑.z));
        }

        // 清理已离队/离线（本帧数据里不存在）的残留状态，避免 Map 无限增长
        if (平滑表.size() > 原始.size()) {
            平滑表.keySet().retainAll(原始.keySet());
        }

        return 结果;
    }

    /**
     * 断开连接/清空缓存时重置（与 {@link 客户端队伍缓存#清除全部()} 同期调用）
     */
    public static void 清除全部() {
        平滑表.clear();
    }

    /**
     * 单个队友的平滑坐标状态：显示坐标每帧朝目标点逼近；首帧与瞬移直接贴合。
     */
    private static final class 平滑坐标 {

        private double x;
        private double y;
        private double z;
        private boolean 已初始化 = false;

        void 逼近(double 目标X, double 目标Y, double 目标Z) {
            if (!已初始化) {
                贴合(目标X, 目标Y, 目标Z);
                return;
            }

            double dx = 目标X - x;
            double dy = 目标Y - y;
            double dz = 目标Z - z;

            // 瞬移（传送/换维度）→ 直接贴合，不播放跨越半张地图的追赶动画
            if (dx * dx + dy * dy + dz * dz > 贴合阈值 * 贴合阈值) {
                贴合(目标X, 目标Y, 目标Z);
                return;
            }

            x += dx * 平滑系数;
            y += dy * 平滑系数;
            z += dz * 平滑系数;
        }

        void 贴合(double 目标X, double 目标Y, double 目标Z) {
            x = 目标X;
            y = 目标Y;
            z = 目标Z;
            已初始化 = true;
        }
    }
}
