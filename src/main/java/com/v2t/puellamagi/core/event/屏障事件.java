// 文件路径: src/main/java/com/v2t/puellamagi/core/event/屏障事件.java

package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.system.ability.barrier.力场护盾屏障实现;
import com.v2t.puellamagi.system.ability.barrier.悬停登记表;
import com.v2t.puellamagi.system.ability.barrier.拦截计费表;
import com.v2t.puellamagi.system.ability.barrier.投射物拦截器;
import com.v2t.puellamagi.foundation.world.实体位移跟踪器;
import com.v2t.puellamagi.常量;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * 球形屏障系统的<b>全局</b>服务端驱动。
 *
 * <h2>为什么这些事不能挂在玩家 tick 上</h2>
 * 玩家 tick 里已经在做"扫描我周围的投射物与生物"，那是<b>以持有者为中心</b>的工作，
 * 持有者不在（下线、换维度、被回放闸门拦下）时不做也无妨。
 *
 * <p>但本类驱动的两件事恰恰相反，它们在"持有者不在了"时<b>最需要执行</b>：</p>
 * <ul>
 *   <li><b>悬停守护</b>：托住投射物的理由消失（关盾/走开/改设置/下线）时要把它放掉。
 *       若挂在持有者的玩家 tick 上，持有者一下线，守护也随之停摆——那支箭就永久
 *       钉在空中了，正是"离开后投射物卡在原地"的成因。</li>
 *   <li><b>拦截标记清理</b>：{@code 本tick已拦截} 是一张"这一 tick 内已处理过"的去重表，
 *       必须在<b>每 tick 结束时</b>清空。之前从没有人调用它，于是那张表只增不减，
 *       同一支箭被拦一次之后<b>永远</b>被判成"已拦截"而直接放行。</li>
 * </ul>
 *
 * <p>结论：以"世界"为中心的工作用 {@link ServerTickEvent.Post} 驱动，
 * 以"持有者"为中心的工作留在玩家 tick。两者按这条判据分工，就不会再出现
 * "某个状态没人管"的缝隙。</p>
 *
 * <h2>为什么现在只传力场护盾一种屏障</h2>
 * 目前只有力场护盾一种 {@code I球形屏障} 实现。将来若有第二种（如无下限），
 * 应改为遍历一个屏障实现注册表，而不是在此处加分支——本类只做"按 tick 转发"，
 * 不该认识具体有哪几种屏障。
 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class 屏障事件 {

    @SubscribeEvent
    public static void 服务端Tick(ServerTickEvent.Post event) {

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }

        // 悬停守护：重判每条记录"托它的理由还成立吗"，不成立即释放。
        // 个人设置改成非悬停策略时，也由这里在下一 tick 把已托住的放掉（实时生效）。
        // 持有者的位移快照由守护内部按需推进（只有真正托着东西的人才需要被跟踪）。
        悬停登记表.守护(server, 力场护盾屏障实现.INSTANCE);

        // 清理本 tick 的去重标记（见类注释：漏掉这一步等于拦截只生效一次）
        投射物拦截器.清理本tick标记();

        // 位移快照的防泄漏清扫：持有者可能下线/死亡/换维度，跟踪器无从得知。
        // 低频足矣（快照本身很小），故按整秒清一次而非每 tick 扫全表。
        if (server.getTickCount() % 20 == 0) {
            实体位移跟踪器.清理过期(server.overworld().getGameTime());
        }
    }

    /**
     * 服务器关闭时清空屏障系统的运行时表。
     *
     * <p>这些表都是运行时状态、不持久化：留着会让下一次开服（单人存档同进程再进）
     * 带着上一局的 UUID 去查实体，白跑一遍且可能误判。</p>
     */
    @SubscribeEvent
    public static void 服务器关闭(ServerStoppingEvent event) {
        悬停登记表.清理全部();
        拦截计费表.清理全部();
        实体位移跟踪器.清理全部();
    }
}
