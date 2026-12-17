// 文件路径: src/main/java/com/v2t/puellamagi/core/event/玩家Tick事件.java

package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.core.network.packets.s2c.队友位置同步包;
import com.v2t.puellamagi.system.ability.barrier.护盾同步器;
import com.v2t.puellamagi.system.ability.barrier.护盾管理器;
import com.v2t.puellamagi.system.ability.能力管理器;
import com.v2t.puellamagi.system.series.系列注册表;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.system.skill.技能能力;
import com.v2t.puellamagi.system.team.队伍管理器;
import com.v2t.puellamagi.system.team.队伍数据;
import com.v2t.puellamagi.foundation.item.绑定物品工具;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.常量;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 玩家Tick事件处理
 *
 * 职责：
 * - 玩家每帧(tick)驱动各系统
 * - 定期清理缓存
 * - 队友位置同步
 *
 * 不含业务逻辑，只做转发给对应管理器
 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class 玩家Tick事件 {

    /**
     * 清理计数器
     * 用于定期执行缓存清理，防止内存泄漏
     * 每200tick（10秒）执行一次
     */
    private static int 清理计数器 = 0;

    /**
     * 队友位置同步间隔（tick）
     *
     * <p>该频率决定"客户端拿到的队友位置有多新"。间隔越大，头像 HUD 越容易看出卡顿；
     * 越小越丝滑但占带宽。客户端已有 {@code 队友位置解算} 做每帧插值/平滑兜底，故这里
     * 只需保证"数据足够新"而无需追到每 tick：2 tick（约 100ms，10Hz）在手感与带宽间取平衡。</p>
     *
     * <p>注：近处队友（客户端有实体）走的是原版实体插值，完全不吃本频率；本频率主要影响
     * 渲染范围外的远处队友。</p>
     */
    private static final int 队友位置同步间隔 = 2;

    @SubscribeEvent
    public static void 玩家Tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer serverPlayer)) return;

        // 调试权限立即清除既有冷却，并同步真实状态；只在发生变化时发包。
        if (玩家能力.应该跳过限制(serverPlayer)) {
            玩家能力.获取技能能力(serverPlayer).ifPresent(cap -> {
                if (cap.清除所有冷却()) 核心事件.同步技能能力(serverPlayer);
            });
        }

        // ==================== 定期清理（每 200 tick） ====================
        清理计数器++;
        if (清理计数器 >= 200) {
            清理计数器 = 0;
            绑定物品工具.清理过期标记();
        }

        // ==================== 死亡抑制结论同步（必须早于回放闸门） ====================
        // "此人当前不该显示死亡"是纯粹的<b>结论广播</b>，不修改玩家任何状态，
        // 故不属于闸门要冻结的"自主逻辑"；而它恰恰在被闸门 return 掉的那些阶段
        // （录制中/等待回放，见 命运回滚死亡抑制源）最需要生效，故放在闸门之前。
        com.v2t.puellamagi.system.death.死亡抑制管理器.tick(serverPlayer);

        // ==================== 回放闸门：被命运接管的玩家冻结所有自主 tick ====================
        // 根因（架构）：能力/技能/系列(含污浊度自然恢复)是玩家"自主逻辑"，回放期间被锁定玩家
        //   完全由帧数据驱动、其状态每帧被 deserializeAttachments 覆盖成录制值。若自主逻辑照常跑：
        //   污浊度自己降一点 → 同帧又被回放覆盖回去 → 数值逐帧抖动（用户实测：HUD 数字抖）。
        // 一处总入口拦截 → 能力/技能/系列/污浊度全部自动冻结，无需为每个系统单独判断（不硬编码）。
        // 注：上面的"定期清理"(内存维护，与状态无关)与下面的"队友位置同步"(位置由帧驱动管、停了反而
        //   让队友看不到回放者) 不在冻结范围——只冻结"会修改玩家自身状态"的自主逻辑。
        if (com.v2t.puellamagi.system.ability.time.epitaph.复刻引擎.玩家是否被锁定(serverPlayer.getUUID())) {
            // 仍同步队友位置（不影响、且回放者位置需让队友可见），但跳过所有自主状态 tick。
            if (serverPlayer.tickCount % 队友位置同步间隔 == 0) {
                同步队友位置(serverPlayer);
            }
            return;
        }

        // ==================== 通用系统 Tick ====================
        能力管理器.tickAll(serverPlayer);
        玩家能力.获取技能能力(serverPlayer).ifPresent(技能能力::tick);
        技能管理器.tickAll(serverPlayer);
        com.v2t.puellamagi.system.resource.出力管理器.更新(serverPlayer);

        // ==================== 力场护盾：散热 / 单元自修复 / 冷却递减 ====================
        // 状态在缓慢连续变化（过热度回落、破口复原），故不每 tick 发包，而是按固定间隔补发：
        // 这些量只驱动"待机透明度"这类缓变视觉，几 tick 延迟看不出来，带宽却差几倍。
        // 受击那一刻的即时同步由 战斗事件.力场护盾拦截 负责，与此处互补。
        if (护盾管理器.tick(serverPlayer)
                && serverPlayer.tickCount % 护盾同步器.散热同步间隔 == 0) {
            护盾同步器.同步(serverPlayer);
        }

        // 力场护盾·物理拦截系统：投射物 CCD 拦截 + 生物刚性阻挡。
        //
        // <b>必须每 tick 执行</b>：投射物检测基于轨迹预测，生物推挤是持续施加的力。
        // 不依赖 tick() 的返回值——那个值表示"状态有变化需要同步"，
        // 与"盾此刻是否该拦截"无关（耐久没变的满状态护盾同样要拦）。
        com.v2t.puellamagi.system.ability.barrier.投射物拦截器.拦截周围投射物(
                serverPlayer,
                com.v2t.puellamagi.system.ability.barrier.力场护盾屏障实现.INSTANCE
        );
        com.v2t.puellamagi.foundation.world.生物阻挡器.阻挡周围生物(
                serverPlayer,
                com.v2t.puellamagi.system.ability.barrier.力场护盾屏障实现.INSTANCE
        );

        // ==================== 通用资源：自然恢复（含恢复延迟判定） ====================
        // 恢复是否发生、发生多少，全由 资源管理器 按各资源类型自己的规则决定；
        // 这里只负责"每 tick 叫它一次"，不掺和任何资源规则（否则规则会散落到事件层）。
        com.v2t.puellamagi.system.resource.资源管理器.tick(serverPlayer);

        // ==================== 系列专属 Tick（分发到对应系列） ====================
        系列注册表.tickPlayer(serverPlayer);

        // ==================== 队友位置同步 ====================
        if (serverPlayer.tickCount % 队友位置同步间隔 == 0) {
            同步队友位置(serverPlayer);
        }
    }

    /**
     * 同步队友位置到客户端
     * 按 {@link #队友位置同步间隔} 定期执行，只同步同队成员的位置
     */
    private static void 同步队友位置(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;

        var teamOpt = 队伍管理器.获取玩家队伍(server, player.getUUID());
        if (teamOpt.isEmpty()) return;

        队伍数据 team = teamOpt.get();
        List<UUID> memberUUIDs = team.获取所有成员UUID();

        List<队友位置同步包.条目> positions = new ArrayList<>();

        for (UUID memberUUID : memberUUIDs) {
            // 跳过自己
            if (memberUUID.equals(player.getUUID())) continue;

            // 获取在线玩家
            ServerPlayer teammate = server.getPlayerList().getPlayer(memberUUID);
            if (teammate == null) continue;

            positions.add(new 队友位置同步包.条目(
                    memberUUID,
                    teammate.getX(),
                    teammate.getEyeY(),
                    teammate.getZ(),
                    teammate.level().dimension().location()
            ));
        }

        if (!positions.isEmpty()) {
            网络工具.发送给玩家(player, new 队友位置同步包(positions));
        }
    }
}
