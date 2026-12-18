// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/system/结界事件.java

package com.v2t.puellamagi.kekkai.system;

import com.v2t.puellamagi.kekkai.content.结界模板注册表;
import com.v2t.puellamagi.常量;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 结界系统的服务端驱动：<b>每 tick 拿每位玩家走过的那条线段去撞面</b>。
 *
 * <h2>为什么必须自己记「上一 tick 在哪」</h2>
 * 穿越判定是线段求交（理由见 {@code 穿越检测器} 类注释），所以需要一个起点。
 * 而现成的三个来源全都不能用：
 * <ul>
 *   <li>{@code getDeltaMovement()}：玩家的移动由客户端上报、服务端直接写坐标，
 *       这个字段对正在走路的玩家常常是零向量。</li>
 *   <li>{@code xOld/yOld/zOld}：由原版在实体 tick 的某个时点刷新，与我们在
 *       {@code ServerTickEvent.Post} 的读取时机谁先谁后由原版内部顺序决定。
 *       一旦刷新发生在读取之前，差值恒为 0——而这种失败是<b>静默</b>的。</li>
 *   <li>{@code 实体位移跟踪器}：它只保留位移向量，不保留<b>起点所在维度</b>。
 *       而本类恰恰要靠维度判断"这一步该拿哪组面去撞"（见 {@link #扫描穿越}）。</li>
 * </ul>
 *
 * <p>故这里自己存一份 {@code (维度, 坐标)} 快照，口径完全由本类掌握。</p>
 *
 * <h2>为什么维度变了就丢弃这一步</h2>
 * 穿越本身会把人搬到另一个维度，无缝传送更是异步完成的。若不管维度直接拿
 * 上一 tick 的坐标当起点，那么切换完成的那一 tick，起点在宿主世界、终点在结界维度，
 * 两者相减得到一条<b>横跨几千格的假位移</b>。这条假线段几乎必然穿过某张面，
 * 于是人刚进来就被立刻弹走——症状是"进结界瞬间又被踢出去"。
 *
 * <p>解决办法是维度一变就只更新快照、不判穿越。代价是切换后的第一 tick 不做判定，
 * 而那一 tick 玩家刚落地、还没来得及移动，没有任何东西会被漏掉。</p>
 *
 * <h2>为什么阶段推进与穿越扫描在同一个 tick 事件里，且顺序固定</h2>
 * 窗口面的开启程度由阶段进度决定（见 {@code 结界阶段#求窗口开度}）。
 * 先推进阶段再扫穿越，则本 tick 用的是<b>刚更新过</b>的进度；
 * 反过来则永远用上一 tick 的进度判定，在阶段切换的那一帧
 * （尤其是「消散中→闭合」，窗口从有到无）会出现"看着已经关了却还能走进去"。
 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class 结界事件 {

    private 结界事件() {
        throw new UnsupportedOperationException("事件类不可实例化");
    }

    /**
     * 玩家 UUID → 上一 tick 的位置快照。
     *
     * <p>不必并发容器：只在服务端主线程的 tick 与登录/登出回调里读写，那些都是同一线程。
     * 用 {@link HashMap} 而非 ConcurrentHashMap 是为了让"这张表只属于主线程"
     * 这件事从类型上就看得出来——换成并发容器反而会诱使别处从其他线程访问。</p>
     */
    private static final Map<UUID, 位置快照> 上一位置 = new HashMap<>();

    /**
     * 一个玩家上一 tick 在哪。
     *
     * @param 维度 那一刻他在哪个维度（判定"这一步能不能算"的关键，见类注释）
     * @param 坐标 那一刻的精确坐标
     */
    private record 位置快照(ResourceKey<Level> 维度, Vec3 坐标) {
    }

    // ==================== tick ====================

    /**
     * 每 tick：推进阶段 → 扫描全部在线玩家的穿越。
     *
     * <p>挂在 {@code ServerTickEvent.Post}：玩家这一 tick 的移动已经全部结算完，
     * 此刻读到的位置是本 tick 的最终位置。在 tick 开始读取位置会取得上一 tick 的结果，
     * 整套判定会稳定地晚一帧。</p>
     */
    @SubscribeEvent
    public static void 服务端Tick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();

        // ① 阶段推进（顺序理由见类注释）。它内部含"没有任何结界就直接返回"的快速路径。
        结界管理器.服务端tick(server);
        // 最后一个入口收束后，返程仍可能在等待客户端回报。
        无缝传送服务.服务端tick(server);

        // ② 穿越扫描。
        // 即使当前没有任何结界也要跑：位置快照必须持续更新，否则下一次展开时
        // 拿到的起点是几分钟前的坐标，等于一条横跨半个世界的假位移。
        long 此刻 = server.overworld().getGameTime();
        for (ServerPlayer 玩家 : server.getPlayerList().getPlayers()) {
            扫描穿越(server, 玩家, 此刻);
        }
    }

    /**
     * 处理一名玩家这一 tick 的位移。
     *
     * <p>先更新快照再判穿越，且<b>无论穿没穿越都更新</b>：若只在没穿越时更新，
     * 那么发生穿越的那一 tick 快照会停在旧位置，下一 tick 又拿它当起点，
     * 于是同一段位移被判定两次。</p>
     *
     * <h3>为什么记的是眼位而不是脚底</h3>
     * 「什么时候算穿过了」这个问题只该有一个答案，而那个答案必须与<b>看到的画面</b>
     * 一致——画面是从眼睛出发的。若判定用脚底，人的头已经探进另一侧、画面本该换了，
     * 判定却还没触发，那段差值就是我们花了很大力气才消灭掉的"闪回"。
     *
     * <p>客户端的每帧判定（{@code 客户端穿越管理器}）用的也是眼位，两边口径必须一样，
     * 否则服务端这条兜底路径会在客户端已经切过去之后再判一次，把人又搬一遍。</p>
     */
    private static void 扫描穿越(MinecraftServer server, ServerPlayer 玩家, long 此刻) {
        ResourceKey<Level> 当前维度 = 玩家.level().dimension();
        Vec3 当前位置 = 玩家.getEyePosition();

        位置快照 旧 = 上一位置.put(玩家.getUUID(), new 位置快照(当前维度, 当前位置));

        // 首次见到他，或他刚换过维度：这一步不判（理由见类注释）
        if (旧 == null || !旧.维度().equals(当前维度)) {
            return;
        }
        // 没动就没有线段可撞。提前退出既省掉六面求交，也避免零长度位移
        // 在 传送面#求穿越 里退化成"分母为零"的边界情形。
        if (旧.坐标().equals(当前位置)) {
            return;
        }

        boolean 穿越了 = 结界管理器.处理穿越(server, 玩家, 旧.坐标(), 当前位置, 此刻);
        if (穿越了) {
            // 落点写回快照：他现在真正在的地方是落点，不是上面读到的 当前位置。
            // 漏掉这一步会让下一 tick 拿"穿越前的位置"当起点，那条线段仍然
            // 穿着同一张面 —— 表现为每 tick 都在循环，人被卡在边界上抖动。
            上一位置.put(玩家.getUUID(),
                    new 位置快照(玩家.level().dimension(), 玩家.getEyePosition()));
        }
    }

    // ==================== 玩家生命周期 ====================

    /**
     * 玩家登录：清掉可能残留的快照，并兜底处理"在结界维度里登录"。
     *
     * <h3>为什么会有人在结界维度里登录</h3>
     * 他上次是在结界内下线的。而结界可能在他离线期间已经收束（{@code 结界管理器#收束}
     * 对离线成员只摘记录、不搬人，因为搬不了）。此时他醒在一个已无归属的 cell 里：
     * 四周没有循环面（结界实例已回收），走出去就是别人的格子或未生成地形。
     *
     * <p>故这里主动检查：若他身在结界维度却<b>不属于任何结界</b>，就送回出生点。
     * 判据取"不属于任何结界"而非"结界不存在"，是因为前者才是真正的失效条件——
     * 结界还在但他已被移出成员名单，同样是无人管的状态。</p>
     */
    @SubscribeEvent
    public static void 玩家登录(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer 玩家)) {
            return;
        }
        // 不保留登录前的快照：他的位置在离线期间可能被任何机制改过，
        // 那个旧坐标已经不代表"上一 tick 在哪"。
        上一位置.remove(玩家.getUUID());

        MinecraftServer server = 玩家.getServer();
        if (server == null) {
            return;
        }
        if (!结界模板注册表.是结界维度(玩家.level().dimension())) {
            return;
        }
        结界实例 所属 = 结界管理器.查询所属(server, 玩家);
        if (所属 != null) {
            // 结界仍有效且他还是成员。服务端这边什么都不缺（成员名单是持久数据），
            // 但客户端那份是纯运行时的，随进程一起没了 —— 必须重建，
            // 否则「命令退不出去」（世界池里没有宿主维度可切）。
            // 详见 结界管理器#登录时恢复结界状态。
            结界管理器.登录时恢复结界状态(玩家, 所属);
            return;
        }
        结界管理器.救出滞留者(玩家);
    }

    /**
     * 玩家登出：移除快照。
     *
     * <p>必须移除而不是留着：他下次登录时若还在表里，第一 tick 就会拿
     * 上次下线的坐标当起点。同一台服务器上换过维度、或被别的传送机制搬过之后，
     * 那条线段可能横跨整个世界。</p>
     *
     * <p>成员名单<b>不动</b>：那是结界的持久状态，"人不在线"不等于"人退出了结界"。
     * 他重新登录时仍应在结界里（登录兜底只处理结界已失效的情形）。</p>
     */
    @SubscribeEvent
    public static void 玩家登出(PlayerEvent.PlayerLoggedOutEvent event) {
        上一位置.remove(event.getEntity().getUUID());
        无缝传送服务.玩家下线(event.getEntity().getUUID());
        无缝切换标记.清除玩家(event.getEntity().getUUID());
    }

    // ==================== 方块保护 ====================

    /**
     * 结界内是否允许挖方块——由该结界的模板决定。
     *
     * <h3>为什么判据是「他属于哪个结界」而不是「他在结界维度里」</h3>
     * 同一个维度里并存着多个结界，各自模板不同：战斗领域不许挖，
     * 「口袋空间」型允许改造（见 {@code 结界模板#允许破坏方块}）。
     * 按维度一刀切就等于让所有结界共享同一条规则，那正是把可破坏性
     * 做成模板字段要避免的事。
     *
     * <h3>为什么只拦 BreakEvent</h3>
     * 这个开关表达的是「玩家不能拆掉这片场景」，而不是「这片场景是不可摧毁的」。
     * 技能造成的方块变化走别的路径，不经过本事件——否则一个不可破坏的结界里，
     * 所有地形破坏类技能都会静默失效，而那是另一回事。
     *
     * <p>创造模式不放行：结界里的「不可破坏」是玩法规则，
     * 而调试需要挖东西时可以直接 {@code dispose} 掉结界。若给创造模式开后门，
     * 就没法在创造模式下验证这条规则本身。</p>
     */
    @SubscribeEvent
    public static void 方块破坏(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer 玩家)) {
            return;
        }
        // 快速排除：绝大多数破坏发生在普通世界里。
        // 问注册表而不是比一个常量：结界维度可以有多个（见 结界模板#求结界维度），
        // 而"他在不在其中之一"这个集合由已注册的模板自然导出。
        if (!结界模板注册表.是结界维度(玩家.level().dimension())) {
            return;
        }
        MinecraftServer server = 玩家.getServer();
        if (server == null) {
            return;
        }
        结界实例 所属 = 结界管理器.查询所属(server, 玩家);
        if (所属 == null) {
            // 在结界维度里却不属于任何结界：他是滞留者（见 玩家登录 的兜底）。
            // 一律禁止——那片空间没有归属，改动它只会留下无人清理的痕迹。
            event.setCanceled(true);
            return;
        }
        if (!所属.获取模板().允许破坏方块()) {
            event.setCanceled(true);
        }
    }

    // ==================== 关服 ====================

    /**
     * 服务器<b>正在</b>关闭：先标记待回收的空间，再清空全部内存态。
     *
     * <p>结界实例本身由 SavedData 持久化，不必处理；但位置快照、握手队列、
     * 切换标记都是纯内存的。单人游戏"退出存档再进另一个"是同一个进程，
     * 不清会让新存档的第一 tick 带着上一局玩家的坐标去做判定。</p>
     *
     * <h3>为什么标记必须在清空<b>之前</b></h3>
     * 判据来自空间册（哪些地方无主）与世界数据（哪些地方正开着）。
     * 清空之后前者就是空表，于是一格也不会被回收——症状是"清理功能静默失效"，
     * 而那种失效不报错、只表现为存档持续变大，极难被注意到。
     *
     * <p>另外这里仍能拿到 {@code server}，且 SavedData 尚未落盘，
     * 故摘掉的空间记录会随本次保存一起生效——记录与文件的删除保持一致。</p>
     */
    @SubscribeEvent
    public static void 服务器关闭(ServerStoppingEvent event) {
        // 顺序关键：标记 → 清空。理由见方法注释。
        结界空间回收器.标记待回收(event.getServer());

        上一位置.clear();
        结界管理器.服务器停止();
        // 空间册也是纯内存态（见 结界空间册 的类注释）：不清会让上一局的
        // 空间描述污染下一个存档，表现为新存档的结界长出别人的内容。
        结界空间册.清空();
    }

    /**
     * 服务器<b>已经</b>停止：真正删掉那些 region 文件。
     *
     * <h3>为什么不能在 {@link #服务器关闭} 里一起做</h3>
     * 那时区块文件<b>正被原版的 IOWorker 持有</b>。删一个正在被写的文件，
     * 在 Windows 上直接失败，在 Linux 上更糟——文件被删掉之后，
     * 尚未落盘的写入会把它重新创建出来，得到一个只有半截数据的 region。
     *
     * <p>{@code ServerStoppedEvent} 发生在存档保存与 IO 线程关闭<b>之后</b>，
     * 那时文件已经没人持有，删除是安全的。</p>
     */
    @SubscribeEvent
    public static void 服务器已停止(ServerStoppedEvent event) {
        结界空间回收器.执行回收();
    }
}
