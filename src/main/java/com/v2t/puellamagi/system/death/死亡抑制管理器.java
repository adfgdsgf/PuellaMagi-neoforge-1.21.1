package com.v2t.puellamagi.system.death;

import com.v2t.puellamagi.api.death.I死亡抑制源;
import com.v2t.puellamagi.core.network.packets.s2c.死亡抑制同步包;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 死亡抑制管理器 —— 「血归零但不许死」这件事的<b>唯一落地处</b>
 *
 * <h2>为什么要有这一层（而不是各成因各自 Mixin）</h2>
 * <p>此前"不许死"只被灵魂宝石假死实现过一次，那套逻辑<b>直接写在假死的三个 Mixin 里</b>
 * （判据写死为"是灵魂宝石系 + 假死标记"）。当预知也需要"命运即将回滚、这一击不该要命"时，
 * 若照抄一遍，就会有两份互不知情的拦截：谁生效取决于 Mixin 顺序，且第三个成因来时再抄第三份。</p>
 *
 * <p>故把成因（{@link I死亡抑制源}）与手段（本类）分开：<b>成因可以无限增加，手段永远只有下面三处</b>。</p>
 *
 * <h2>「不许死」到底要做哪三件事（缺一不可）</h2>
 * <ol>
 *   <li><b>服务端：{@code isDeadOrDying()} 返回 false</b>（{@link #是否抑制死亡}）。
 *       这是<b>治本的那一处</b>——原版 {@code LivingEntity.hurt} 靠它判断"这次伤害要不要走死亡流程"，
 *       返回 false 则 {@code die()} 压根不会被调用，玩家死亡战报包不下发，
 *       客户端<b>因此</b>不会弹"你死了 / 重生 / 标题屏幕"。
 *       <p><b>关键教训</b>：不要试图去 cancel {@code LivingEntity.die} 来阻止重生界面——
 *       {@code ServerPlayer} <b>重写了 die() 且不调 super</b>，注入 {@code LivingEntity.die}
 *       对玩家<b>根本不会触发</b>。重生界面只能从 {@code isDeadOrDying} 这一处拦住。</li>
 *   <li><b>客户端：不倒地</b>（{@link #客户端是否抑制死亡}→ 取消 {@code tickDeath}）。
 *       客户端血量为 0 时自己会跑死亡动画（尸体躺倒），与服务端是否发死亡包无关。</li>
 *   <li><b>客户端：不泛红</b>（同上 → {@code getWhiteOverlayProgress} 归零）。
 *       原版对"将死"实体叠红色受伤覆盖层，同样是客户端本地表现。</li>
 * </ol>
 *
 * <h2>双端职责：服务端判定、客户端只拿结论</h2>
 * <p>判定依据（能力/阶段/标记）全是服务端权威数据，客户端没有。故服务端在<b>结论变化时</b>
 * 用 {@link 死亡抑制同步包} 推一个布尔过去，客户端表现层只读这个布尔。
 * 这与假死原先"自己发一个假死同步包"是同一手法，但现在<b>与具体成因无关</b>——
 * 无论因为假死还是因为命运回滚，客户端拿到的都是同一个"此人当前不该显示死亡"。</p>
 *
 * <h2>为什么"停在 0 血"是安全的</h2>
 * <p>死亡流程未被触发 → {@code dead} 仍为 false、不走死亡计时；血量停在 0 期间
 * 后续 {@code hurt} 也照常被拦（判定与血量无关，只看源）。至于最终怎么收场，
 * 由各成因自己负责（假死靠回血退出、预知靠回滚硬置血量），本层不介入。</p>
 */
public final class 死亡抑制管理器 {

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/DeathSuppress");

    /**
     * 服务端已同步给客户端的结论（玩家 → 上次推送值）
     *
     * <p>只为<b>去重发包</b>存在：判定每 tick 都可能被问很多次，但结论极少变化。
     * 不作为判定依据（判定永远现算，避免出现"缓存与真相不一致"的第二真相）。</p>
     */
    private static final Set<UUID> 已通知抑制中 = ConcurrentHashMap.newKeySet();

    // ==================== 客户端状态 ====================

    /**
     * 客户端侧结论：玩家UUID → 该玩家当前是否被抑制死亡
     *
     * <p>含本地玩家自己（服务端会同时发给本人与追踪者），故不需要像旧假死那样
     * 分"自己"和"别人"两套字段——一张表统一回答，减少一处状态。</p>
     *
     * <p>不加 {@code @OnlyIn(Dist.CLIENT)}：本字段被<b>双端共用</b>的
     * {@link #是否抑制死亡(LivingEntity)} 读取，标注了会让专用服务端加载该方法时出问题。
     * 服务端这张表永远为空（没人往里写），故留着无害。</p>
     */
    private static final Set<UUID> 客户端抑制中 = ConcurrentHashMap.newKeySet();

    private 死亡抑制管理器() {}

    public static java.util.OptionalDouble 受击本体生命(LivingEntity entity,net.minecraft.world.damagesource.DamageSource damage) {
        if (entity instanceof ServerPlayer p) {
            for (var source:死亡抑制注册表.全部()) {
                var health=source.受击本体生命(p,damage);
                if (health.isPresent()) return health;
            }
        }
        return java.util.OptionalDouble.empty();
    }

    public static java.util.Optional<net.minecraft.world.phys.Vec3> 重构基点(LivingEntity 实体) {
        return 生命核心(实体).map(source -> source.重构基点((ServerPlayer)实体));
    }

    public static java.util.Optional<com.v2t.puellamagi.api.death.I死亡抑制源> 生命核心(LivingEntity 实体) {
        if (实体 instanceof ServerPlayer player) {
            for (var source:死亡抑制注册表.全部()) {
                if (source.生命独立于身体(player)) return java.util.Optional.of(source);
            }
        }
        return java.util.Optional.empty();
    }

    // ==================== 初始化 ====================

    /**
     * 登记全部内置死亡抑制源
     *
     * <p>放在本类而非各系统自己找地方注册：注册是<b>一次性装配</b>，集中一处能一眼看全
     * "当前有哪些理由能让人不死"。新增成因时只在这里加一行。</p>
     */
    public static void 初始化() {
        死亡抑制注册表.注册(com.v2t.puellamagi.system.heartseed.魔力身.INSTANCE);
        死亡抑制注册表.注册(com.v2t.puellamagi.system.soulgem.effect.空血假死死亡抑制源.INSTANCE);
        死亡抑制注册表.注册(com.v2t.puellamagi.system.ability.time.epitaph.命运回滚死亡抑制源.INSTANCE);
        死亡抑制注册表.注册(com.v2t.puellamagi.system.adaptation.临界保护死亡抑制源.INSTANCE);
        LOGGER.info("死亡抑制系统初始化完成，共 {} 个源", 死亡抑制注册表.获取数量());
    }

    // ==================== 服务端：聚合判定 ====================

    /**
     * 此刻是否要抑制该玩家的死亡（服务端权威判定）
     *
     * <p>语义为<b>任一源为真即抑制</b>：多个成因同时成立时（如既在假死又在录制中受致命伤），
     * 它们都主张"不该死"，取或即可，无需优先级。</p>
     *
     * <p><b>调用方注意</b>：本方法会被 {@code isDeadOrDying} 的注入调用，故实现内部
     * 及各源都<b>不得</b>再调 {@code isDeadOrDying}（会无限递归）。</p>
     */
    public static boolean 是否抑制死亡(ServerPlayer 玩家) {
        if (玩家 == null) return false;

        for (I死亡抑制源 源 : 死亡抑制注册表.全部()) {
            if (源.是否抑制死亡(玩家)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 双端统一入口：某实体此刻是否被抑制死亡
     *
     * <h3>为什么必须双端，而不是只判服务端</h3>
     * <p>{@code isDeadOrDying()} 在<b>两端都会被调用</b>，且两端各有各的后果：
     * 服务端决定"要不要走死亡流程"，客户端决定"要不要画成将死的样子"（倒地、泛红）。
     * 若只在服务端抑制，客户端仍会自己把 0 血的人画成尸体——这正是被修掉的一个回归
     * （原先能工作的实现判的是 {@code Player} 双端，我一度收窄成 {@code ServerPlayer}）。</p>
     *
     * <h3>两端的判据来源不同，但结论同一</h3>
     * <ul>
     *   <li>服务端：现算——遍历各 {@link I死亡抑制源}（权威数据只在这边）。</li>
     *   <li>客户端：读同步来的结论（{@link #客户端是否抑制死亡}），不自行判定。</li>
     * </ul>
     *
     * <p>调用方（Mixin）因此无需自己分端，问这一个方法即可。</p>
     */
    public static boolean 是否抑制死亡(LivingEntity 实体) {
        if (!(实体 instanceof Player 玩家)) return false;

        if (玩家 instanceof ServerPlayer 服务端玩家) {
            return 是否抑制死亡(服务端玩家);
        }
        return 玩家.level().isClientSide && 客户端是否抑制死亡(玩家);
    }

    /**
     * 每 tick 重算结论，变化时同步客户端
     *
     * <p>为什么是"轮询 + 变化才发包"而非"各成因在自己状态变化时通知"：
     * 抑制结论是<b>多个源的或</b>，任一源的任一内部字段变化都可能翻转它——
     * 要求每个源在自己每处状态变更点都记得通知，是必然会漏的约定。
     * 现算一次的成本是遍历几个源做几个布尔判断，换来"结论永不失同步"。</p>
     */
    public static void tick(ServerPlayer 玩家) {
        boolean 当前 = 是否抑制死亡(玩家);
        UUID 玩家UUID = 玩家.getUUID();
        boolean 上次 = 已通知抑制中.contains(玩家UUID);

        if (当前 == 上次) return;

        if (当前) {
            已通知抑制中.add(玩家UUID);
        } else {
            已通知抑制中.remove(玩家UUID);
        }
        同步(玩家, 当前);

        LOGGER.debug("玩家 {} 死亡抑制结论变为 {}", 玩家.getName().getString(), 当前);
    }

    /**
     * 把结论推给"本人 + 能看见他的人"
     *
     * <p>要发给追踪者，因为倒地/泛红是<b>别人也会看到</b>的表现；
     * 要发给本人，因为第三人称下自己也在画面里。</p>
     */
    private static void 同步(ServerPlayer 玩家, boolean 抑制中) {
        网络工具.发送给追踪者和自己(玩家, new 死亡抑制同步包(玩家.getUUID(), 抑制中));
    }

    /**
     * 强制重发当前结论（登录 / 维度切换等"客户端刚建立视野"的时刻）
     */
    public static void 强制同步(ServerPlayer 玩家) {
        boolean 当前 = 是否抑制死亡(玩家);
        if (当前) {
            已通知抑制中.add(玩家.getUUID());
        } else {
            已通知抑制中.remove(玩家.getUUID());
        }
        同步(玩家, 当前);
    }

    public static void 玩家下线(UUID 玩家UUID) {
        已通知抑制中.remove(玩家UUID);
    }

    public static void 清除全部() {
        已通知抑制中.clear();
    }

    // ==================== 客户端：只读结论 ====================

    @OnlyIn(Dist.CLIENT)
    public static void 设置客户端结论(UUID 玩家UUID, boolean 抑制中) {
        if (抑制中) {
            客户端抑制中.add(玩家UUID);
        } else {
            客户端抑制中.remove(玩家UUID);
        }
    }

    /**
     * 客户端：该玩家是否应当<b>不显示</b>死亡表现（不倒地、不泛红）
     */
    public static boolean 客户端是否抑制死亡(Player 玩家) {
        return 玩家 != null && 客户端抑制中.contains(玩家.getUUID());
    }

    @OnlyIn(Dist.CLIENT)
    public static void 清理客户端状态() {
        客户端抑制中.clear();
    }
}
