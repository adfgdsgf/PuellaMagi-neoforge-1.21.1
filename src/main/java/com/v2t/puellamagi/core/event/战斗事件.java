// 文件路径: src/main/java/com/v2t/puellamagi/core/event/战斗事件.java

package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.api.calamity.易损放大范围;
import com.v2t.puellamagi.core.config.力场护盾配置;
import com.v2t.puellamagi.core.config.灾厄配置;
import com.v2t.puellamagi.system.ability.barrier.护盾伤害分类;
import com.v2t.puellamagi.system.ability.barrier.护盾管理器;
import com.v2t.puellamagi.system.ability.barrier.护盾同步器;
import com.v2t.puellamagi.system.ability.calamity.易损世界数据;
import com.v2t.puellamagi.system.ability.calamity.易损管理器;
import com.v2t.puellamagi.system.ability.calamity.灾厄伤害归属;
import com.v2t.puellamagi.system.ability.time.epitaph.影响记录工具;
import com.v2t.puellamagi.system.ability.time.epitaph.预知状态管理;
import com.v2t.puellamagi.system.team.队伍管理器;
import com.v2t.puellamagi.常量;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import com.v2t.puellamagi.core.event.护甲结算前事件;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.UUID;

/**
 * 战斗事件处理
 *
 * 职责：
 * - 友伤控制（队伍系统）
 * - 时间删除期间的伤害/效果拦截
 * - 伤害和击杀的影响记录（预知系统用）
 *
 * 不含业务逻辑，只做判断和转发
 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class 战斗事件 {

    /**
     * 友伤控制
     *
     * 使用LivingIncomingDamageEvent在hurt()最早阶段拦截
     * cancel后完全不触发：伤害、受击动画、击退、音效
     *
     * 检查攻击者的个人配置：
     * - A开友伤、B关友伤 → A打B有伤害，B打A无伤害
     */
    @SubscribeEvent
    public static void 攻击事件(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;

        if (!(event.getEntity() instanceof ServerPlayer target)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)) return;
        if (attacker.equals(target)) return;

        MinecraftServer server = attacker.getServer();
        if (server == null) return;

        if (!队伍管理器.是否同队(server, attacker.getUUID(), target.getUUID())) return;

        // 友伤开关已迁入玩家个人设置（与队伍解耦）。这里仍先判同队，再读攻击者的友伤设置。
        if (!com.v2t.puellamagi.system.settings.玩家设置管理器.获取布尔(attacker, "friendlyFire")) {
            event.setCanceled(true);
        }
    }

    /**
     * 时间删除期间：拦截对使用者的新外部伤害
     *
     * 只拦截来源是实体/玩家的伤害
     * 环境伤害（火/溺水/窒息/摔落/虚空）不拦截
     * 已有效果的持续伤害不拦截
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 时删伤害拦截(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer target)) return;

        UUID targetUUID = target.getUUID();

        // 检查目标是否在时间删除中
        if (!预知状态管理.是否时间删除中(targetUUID)) return;

        // 判断伤害来源
        net.minecraft.world.damagesource.DamageSource source = event.getSource();

        // 有实体来源的伤害 → 拦截（怪/玩家攻击、投射物等）
        if (source.getEntity() != null || source.getDirectEntity() != null) {
            event.setCanceled(true);
            return;
        }

        // 环境伤害不拦截 → 正常受伤
        // 火/溺水/窒息/摔落/虚空/饥饿等全部放行
    }

    /**
     * 时间删除期间：拦截对使用者施加的新效果
     *
     * 已有的效果正常tick
     * 只拦截新施加的（时删后来的）
     */
    @SubscribeEvent
    public static void 时删效果拦截(MobEffectEvent.Applicable event) {
        if (event.getEntity().level().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer target)) return;

        UUID targetUUID = target.getUUID();
        if (!预知状态管理.是否时间删除中(targetUUID)) return;

        // 检查这个效果是不是已有的（时删前就有的）
        net.minecraft.world.effect.MobEffectInstance incoming = event.getEffectInstance();
        if (incoming == null) return;

        // 如果玩家身上已经有这个效果 → 放行（已有的正常tick）
        if (target.hasEffect(incoming.getEffect())) return;

        // 新效果 → 拦截
        event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    /**
     * 易损放大（debuff 式）：对打到"有易损目标"的伤害，按目标易损倍率放大最终伤害。
     *
     * <p>易损不再是灾厄伤害公式内的乘数，而是挂在目标身上的易伤状态——任何符合"放大范围"的伤害
     * 在结算时都被放大，与普通武器/灾厄伤害一视同仁。放大范围（仅使用者来源 / 所有伤害）由配置决定：</p>
     * <ul>
     *     <li><b>所有伤害</b>：任何来源都放大。</li>
     *     <li><b>仅使用者来源</b>：只放大"曾标记过该目标的使用者（及其下属）"造成的伤害——
     *         归属经 {@link 灾厄伤害归属} 解析（含灾厄事件上下文标注与下属主人链），
     *         资格查 {@link 易损世界数据#是否曾标记}（取消标记后、易损退完前仍有效）。</li>
     * </ul>
     *
     * <p>用 {@code 护甲结算前事件}（护甲结算前、可改 amount）：放大的是"最终落到血量上的伤害"，
     * 符合"更脆弱→最终更疼"的语义。NORMAL 优先级，早于记录伤害（LOWEST）结算。</p>
     */
    @SubscribeEvent
    public static void 易损放大(护甲结算前事件 event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.isCanceled()) return;

        LivingEntity 目标 = event.getEntity();
        if (目标.getServer() == null) return;

        // 目标当前易损倍率；≤最低(1.0)说明没有有意义的易损，直接跳过
        float 倍率 = 易损管理器.获取易损倍率(目标.getServer(), 目标.getUUID());
        if (倍率 <= 易损管理器.最低倍率) return;

        // 按放大范围判定本次伤害是否吃放大
        if (!本次伤害吃易损(event, 目标)) return;

        event.setAmount(event.getAmount() * 倍率);
    }

    /**
     * 判定本次伤害是否符合"易损放大范围"
     *
     * @return true=应放大
     */
    private static boolean 本次伤害吃易损(护甲结算前事件 event, LivingEntity 目标) {
        易损放大范围 范围 = 灾厄配置.获取易损放大范围();
        if (范围 == 易损放大范围.所有伤害) {
            return true; // 通杀
        }
        // 仅使用者来源：解析归属使用者（含灾厄事件标注 / 下属主人链），查是否为该目标的曾标记者
        java.util.UUID 归属 = 灾厄伤害归属.解析归属使用者(event.getSource());
        if (归属 == null) return false;
        return 易损世界数据.获取(目标.getServer()).是否曾标记(目标.getUUID(), 归属);
    }

    /**
     * 力场护盾拦截 · 第一段：<b>整发吃下</b>时在 attack 阶段拦掉。
     *
     * <h3>为什么必须在这个阶段拦</h3>
     * {@code 护甲结算前事件.setCanceled} 只能阻止<b>掉血</b>，拦不掉击退与受击抖动——
     * 那些是 {@code LivingEntity.hurt} 在更早的位置就已经做掉的事（受伤动画、
     * knockback、受击音效、红色闪烁），到 hurt 事件时早已既成事实。
     * 于是玩家会看到"盾挡住了、血没掉，但人被打得一顿抖还往后飞"——
     * 这与"完全免疫"的语义正好相反。只有 {@code LivingIncomingDamageEvent} 被取消，
     * 整个 hurt 流程才压根不会开始，一切受击反馈随之消失。
     *
     * <h3>两段的分工：本段"全有或全无"，另一段负责"吃下一部分"</h3>
     * attack 阶段只能整发取消、无法改数值，所以它<b>只能</b>处理"护盾把这一发完整吃下"的情形。
     * 需要留下残余伤害的两种情况都归 hurt 阶段（见 {@link #力场护盾部分拦截}）：
     * <ul>
     *     <li><b>减免比例 &lt; 100%</b>：按设计就该留一部分疼在身上，
     *         此时保留击退与抖动反而是<b>正确</b>的。</li>
     *     <li><b>护盾买不起整发</b>：耐久不够，吃下它买得起的部分，
     *         溢出的差额照常打到玩家身上（这正是"护盾不再必定免疫一次"的落点）。</li>
     * </ul>
     *
     * <p><b>两段严格互斥</b>：本方法在"买不起整发"时<b>提前退出且不调结算</b>，
     * 于是一发伤害的耐久<b>只会被扣一次</b>。若这里先扣一遍再放它去 hurt 阶段又扣一遍，
     * 表现就是护盾耐久掉得莫名其妙地快——这类重复记账极难从现象反推，故用
     * "谁拦下谁记账、拦不下就完全不碰"这条结构性约束来杜绝。</p>
     *
     * <p><b>优先级 NORMAL</b>：晚于时删伤害拦截（HIGHEST，那是"这一击根本不存在"），
     * 早于友伤判定无所谓——两者都取消事件，谁先都一样。</p>
     */
    @SubscribeEvent
    public static void 力场护盾完全拦截(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer target)) return;

        // 部分减免交给 hurt 阶段处理（那里才能改数值）
        if (力场护盾配置.获取伤害减免比例() < 1f) return;

        // 源自自身状态的伤害（已着火的烧伤、已中的毒、饥饿、窒息…）护盾完全不介入：
        // 伤害源已经在壳内，包在体外的球面拦不到任何东西。详见 护盾伤害分类。
        if (护盾伤害分类.是否源自自身状态(event.getSource())) return;

        float 原始伤害 = event.getAmount();
        if (原始伤害 <= 0f) return;

        // 受伤冷却（无敌帧）判定：必须在扣耐久之前
        float 应结算伤害 = 求应结算伤害(target, event.getSource(), 原始伤害);
        if (应结算伤害 <= 0f) {
            // 原版本来就会忽略这一发（冷却中且不比上次更疼）→ 护盾也不该记账，
            // 但仍要取消事件：否则伤害会继续走到 hurt 阶段。
            event.setCanceled(true);
            return;
        }

        // 买不起整发 → 本段无能为力（只能整发取消），交给 hurt 阶段吃一部分、留溢出。
        // 这里<b>刻意不调结算</b>：记账权归真正拦下它的那一段，见方法注释"两段严格互斥"。
        if (护盾管理器.求可承受伤害(target) < 应结算伤害) return;

        护盾管理器.拦截结果 结果 = 护盾管理器.结算拦截(target, 应结算伤害, 求来袭来源(event));
        if (!结果.是否拦下()) return;

        // 整发取消：伤害、击退、受击抖动、音效全部不发生
        event.setCanceled(true);

        // 由我们自己写回无敌帧——原版设置它的那段代码已被上面的取消短路掉了。
        // 不写回则燃烧/爆炸这类每 tick 或多段结算的伤害会被逐次全额记账。
        施加受伤冷却(target, event.getSource(), 应结算伤害);

        推送护盾变化(target, 结果);
    }

    /**
     * 复刻原版的受伤冷却（无敌帧）门槛，算出<b>本次真正该结算多少伤害</b>。
     *
     * <h3>为什么护盾必须自己做这件事</h3>
     * 护盾在 {@code LivingIncomingDamageEvent} 阶段就把伤害整发取消了（为了同时免掉击退与受击抖动），
     * 于是原版 {@code LivingEntity.hurt} 里那套无敌帧逻辑<b>压根不会执行</b>。
     * 结果是原版本来会忽略的重叠伤害全都变成真实命中：燃烧每 tick 判定一次、
     * 爆炸一瞬间多段结算，护盾耐久于是掉得异常快（实测"烧伤很快就把耐久耗尽"正是此因）。
     *
     * <h3>原版的规则</h3>
     * {@code invulnerableTime > 10} 时处于冷却窗口：
     * <ul>
     *     <li>新伤害 &le; {@code lastHurt} → <b>整发忽略</b>；</li>
     *     <li>新伤害 &gt; {@code lastHurt} → 只结算<b>差额</b>（"更疼的那部分"补上）。</li>
     * </ul>
     * 冷却窗口外则全额结算。本方法返回的就是这个结算量。
     *
     * <h3>为什么不靠"猜哪些伤害类型有无敌帧"</h3>
     * 判据取自原版<b>唯一的真实依据</b>——伤害类型上的 {@code BYPASSES_COOLDOWN} 标签，
     * 而不是按伤害来源硬编码一张"燃烧/窒息/摔落算不算"的名单。于是任何 mod
     * （包括自定义穿透无敌帧的伤害类型）只要按原版方式声明，护盾就自动与它一致：
     * 该穿透的照常逐次记账，不该穿透的自动被冷却窗口吸收。名单式的判断迟早与
     * 某个 mod 的行为分叉，而标签是双方共用的同一个事实。
     *
     * @return 本次该拿去扣耐久的伤害量；0 表示原版本来就会忽略这一发
     */
    private static float 求应结算伤害(ServerPlayer target,
                                      net.minecraft.world.damagesource.DamageSource 来源,
                                      float 原始伤害) {
        // 声明可穿透受伤冷却 → 与原版一致地逐次全额结算（着火直伤、魔法伤害等）
        if (来源.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN)) {
            return 原始伤害;
        }
        // 不在冷却窗口内 → 全额
        if (target.invulnerableTime <= 10) {
            return 原始伤害;
        }
        // 冷却窗口内：只结算比"上次那一发"更疼的差额
        float 上次伤害 = (target instanceof com.v2t.puellamagi.api.access.I受伤冷却访问 访问)
                ? 访问.puellamagi$getLastHurt()
                : 0f;
        return Math.max(0f, 原始伤害 - 上次伤害);
    }

    /**
     * 护盾吃下这一发后，<b>代替原版</b>写回受伤冷却状态。
     *
     * <p>原版在真正造成伤害时会设置 {@code invulnerableTime = 20} 与
     * {@code lastHurt = 本次伤害}，但那段代码已被 attack 阶段的取消短路掉。
     * 不补这一步，冷却窗口就永远不会建立，重叠伤害会被逐次全额记账。</p>
     *
     * <p>可穿透冷却的伤害类型<b>不写</b>：原版对它们也不建立冷却窗口，
     * 若我们擅自写上，反而会让本该连续生效的伤害被后续判定吸收掉。</p>
     */
    private static void 施加受伤冷却(ServerPlayer target,
                                     net.minecraft.world.damagesource.DamageSource 来源,
                                     float 已结算伤害) {
        if (来源.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN)) {
            return;
        }
        // 冷却窗口内的后续伤害只补差额，故 lastHurt 记"窗口内见过的最大值"
        float 上次伤害 = (target instanceof com.v2t.puellamagi.api.access.I受伤冷却访问 访问)
                ? 访问.puellamagi$getLastHurt()
                : 0f;
        float 新值 = (target.invulnerableTime > 10)
                ? Math.max(上次伤害, 已结算伤害)
                : 已结算伤害;

        if (target instanceof com.v2t.puellamagi.api.access.I受伤冷却访问 访问) {
            访问.puellamagi$setLastHurt(新值);
        }
        target.invulnerableTime = 20; // 与原版 hurt 的取值一致
    }

    /**
     * 力场护盾拦截 · 第二段：<b>吃不下整发</b>时在 hurt 阶段吃一部分、留溢出。
     *
     * <h3>本段负责的两种"留下残余"</h3>
     * <ul>
     *     <li><b>减免比例 &lt; 100%</b>：按设计就该留一部分疼在身上。</li>
     *     <li><b>护盾买不起整发</b>：耐久不够，吃下买得起的部分，
     *         溢出的差额照常掉血。<b>这正是"护盾不再必定免疫一次伤害"的落点</b>——
     *         残盾挨重击时会被打穿，而不是用最后一丝耐久免掉一发核弹。</li>
     * </ul>
     *
     * <p>两种情形共用同一段代码，因为它们要做的事完全相同：<b>按护盾实际吃下的量扣 amount</b>。
     * 分开写会有两处 setAmount，迟早在其中一处漏掉某个判据。</p>
     *
     * <h3>为什么残余只能在 hurt 阶段处理</h3>
     * attack 阶段没有"改数值"这个能力，只能整发取消（那也正是它<b>唯一</b>能做到
     * 免掉击退与红闪的原因）。要留下残余伤害就必须能改 amount，只有这里能改。
     *
     * <p>代价是<b>击退与受击抖动会保留</b>。这在语义上是对的：人确实被打到了
     * （只是疼得少些），本来就该有反应。</p>
     *
     * <p>此时原版已经处理受伤冷却与格挡，护甲和抗性尚未参与计算。
     * 普通命中按原始数值结算，冷却中的连续命中只结算差额。</p>
     *
     * <p><b>优先级 HIGH</b>：早于易损放大（NORMAL）与伤害记录（LOWEST）。护盾是"这一击有没有
     * 真正打到人"的前置判定——被盾吃掉的部分压根不该参与后续的易损放大与影响记录，
     * 否则会出现"盾挡住了，却仍按放大后的伤害记进了预知影响"这种错账。</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void 力场护盾部分拦截(护甲结算前事件 event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer target)) return;

        // 与 attack 阶段同一判据：自身状态的伤害护盾不介入（见 护盾伤害分类）
        if (护盾伤害分类.是否源自自身状态(event.getSource())) return;

        float 原始伤害 = event.getAmount();
        if (原始伤害 <= 0f) return;

        // 整发已被 attack 阶段吃下（连事件都取消了）→ 走不到这里。
        // 但"减免 100% 且护盾买得起"这一组合必须显式让开：否则同一发会被两段各扣一次耐久。
        // 判据与 attack 阶段的退出条件<b>互为反面</b>，故恰好有一段会记账，不重不漏。
        if (力场护盾配置.获取伤害减免比例() >= 1f
                && 护盾管理器.求可承受伤害(target) >= 原始伤害) {
            return;
        }

        护盾管理器.拦截结果 结果 = 护盾管理器.结算拦截(target, 原始伤害, 求来袭来源(event));
        if (!结果.是否拦下()) return;

        // 溢出 = 护盾没吃下的部分，照常落到血量上。
        // 曾经这里的减免量按全额算而不看耐久够不够，于是溢出恒为 0——
        // 那就是"护盾必定能免疫一次伤害"的由来（详见 护盾管理器.结算拦截）。
        event.setAmount(Math.max(0f, 原始伤害 - 结果.减免伤害()));
        推送护盾变化(target, 结果);
    }

    /**
     * 取本次伤害的"来袭物体"：直接实体优先，退化到攻击者。
     *
     * <p>投射物本体比射手更能代表来向，也更能代表"打过来的东西有多大"
     * （护盾据此决定光斑覆盖几格）。两个阶段共用本方法，口径不会分叉。</p>
     */
    private static Entity 求来袭来源(net.neoforged.neoforge.event.entity.living.LivingEvent event) {
        net.minecraft.world.damagesource.DamageSource 来源 =
                (event instanceof LivingIncomingDamageEvent 攻击)
                        ? 攻击.getSource()
                        : ((护甲结算前事件) event).getSource();
        return 来源.getDirectEntity() != null ? 来源.getDirectEntity() : 来源.getEntity();
    }

    /**
     * 拦下之后的两次推送：连续状态整体同步 + 受击脉冲。
     *
     * <p>两个阶段（完全/部分减免）拦下后要做的事完全相同，故收在一处——
     * 否则一边改了另一边忘改，会表现为"某种减免方式下盾不亮"。</p>
     */
    private static void 推送护盾变化(ServerPlayer target, 护盾管理器.拦截结果 结果) {
        // 连续状态已变（耐久度）→ 立刻整体同步一次。
        // 若本次打爆了盾，这一发同步会告知客户端"护盾已关闭"。
        护盾同步器.同步(target);

        // 受击与崩解都是<b>一次性事件</b>，走独立的脉冲包，不搭状态包的车。
        //
        // 状态包会按固定间隔补发，若把方向与时刻塞进去，每次补发都等于让客户端
        // "又看见"同一次事件；且一个包只有一个槽位，连击必然互相覆盖。
        // 脉冲包一次事件发一个、绝不补发，故可叠加、不重播。详见 护盾受击包 类注释。
        //
        // 两者<b>互斥</b>：打爆的那一击播的是"整面盾从这里开始瓦解"，
        // 而不该同时再亮一次受击光斑——那一刻盾已经没了，光斑无处可亮。
        if (结果.触发崩解()) {
            护盾同步器.发崩解脉冲(target, 结果.来袭方向());
        } else {
            护盾同步器.发受击脉冲(target, 结果.来袭方向(), 结果.核心格数());
        }
    }

    /**
     * 力场护盾：生效期间<b>阻止点燃</b>。
     *
     * <h3>为什么这是"拦住起因"的必然推论而不是额外功能</h3>
     * 踩进火里的那一下已经被护盾拦下了（{@code IN_FIRE} 属壳外伤害）。既然那一下
     * 没能作用到人身上，玩家<b>就不该着火</b>——起始效果没生效，后续的持续烧伤
     * 压根不该存在。若只拦伤害却让人烧起来，就会出现"盾挡住了火，但人却在烧"
     * 这种自相矛盾的状态，而且那之后的烧伤属于自身状态、护盾又不管，
     * 等于护盾完全没起作用。
     *
     * <p>用 {@code seconds = 0} 而不是取消事件：Forge 的点燃事件没有 cancel，
     * 把时长改成 0 是标准做法（等价于不点燃）。</p>
     *
     * <p><b>开盾前</b>就烧着的火不会被扑灭：那是已经发生的事，开一层壳不能倒回去。
     * 这与"盾挡住了新泼的一瓶药水，但挡不掉已经在血里的毒"是同一条原则。</p>
     */
    @SubscribeEvent
    public static void 力场护盾阻止点燃(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer target)) return;
        if (target.level().isClientSide) return;
        if (!护盾管理器.是否生效(target)) return;

        // 每 tick 掐掉剩余燃烧时间，等价于"火根本没点上"。
        //
        // 为什么用 tick 轮询而不是拦截某个点燃事件：Forge 在 1.20.1 没有提供
        // 可取消的"实体被点燃"事件，而点燃的来源五花八门（站在火里、岩浆、
        // 着火的箭、附魔武器、闪电、mod 的自定义来源）。逐个去 hook 既不可能穷尽，
        // 也会与各 mod 的实现方式绑死。而"盾生效期间身上就不该有火"是一个
        // <b>状态不变式</b>——每 tick 把它恢复成真，任何来源都自动被覆盖。
        //
        // 放在 END 阶段：此时本 tick 内所有可能的点燃都已发生，清理不会被随后覆盖。
        if (target.getRemainingFireTicks() > 0) {
            target.clearFire();
        }
    }

    /**
     * 力场护盾：生效期间<b>阻止新的有害效果附加</b>（中毒、凋零、缓慢…）。
     *
     * <h3>同样是"拦住起因"的推论</h3>
     * 喷溅药水、蜜蜂的毒针、凋零骷髅的攻击——这些都要先穿过壳才能给你上效果。
     * 既然壳把那一下拦下了，效果就不该附加上来。否则会出现"盾挡住了药水瓶，
     * 人却中了毒"，而中毒之后的伤害属于自身状态、护盾不管，护盾等于白挡。
     *
     * <h3>为什么只拦<b>有害</b>效果</h3>
     * 力场是防护装置，没有理由把队友泼来的治疗、迅捷、抗火一并挡掉——
     * 那会让开盾变成"拒绝一切外部影响"，玩家反而不敢开。判据取效果自己声明的
     * {@code MobEffectCategory}，不是硬编码一张效果名单：任何 mod 的效果
     * 只要按原版方式声明类别，这里就自动分类正确。
     *
     * <p>已经在身上的效果不受影响（只拦"新施加"）：与点燃同理，
     * 开盾不能倒回去清掉已有状态。这与 {@code 时删效果拦截} 的判据口径一致。</p>
     */
    @SubscribeEvent
    public static void 力场护盾阻止效果(MobEffectEvent.Applicable event) {
        if (event.getEntity().level().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer target)) return;
        if (!护盾管理器.是否生效(target)) return;

        net.minecraft.world.effect.MobEffectInstance 效果 = event.getEffectInstance();
        if (效果 == null) return;

        // 只拦有害效果：护盾没理由把治疗与增益也挡在外面（见方法注释）
        if (效果.getEffect().value().getCategory()
                != net.minecraft.world.effect.MobEffectCategory.HARMFUL) {
            return;
        }

        // 身上已有的同种效果不拦：那是开盾前就发生的事，只拦新附加的
        if (target.hasEffect(效果.getEffect())) return;

        event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    /**
     * 回放期间：记录伤害到影响记录（时间删除结算用）
     *
     * 记录所有实体间的伤害（不只是使用者的），结算时按来源筛选。
     * LOWEST 优先级：在易损放大（NORMAL）之后执行，记录的是放大后的最终伤害。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void 记录伤害(护甲结算前事件 event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.isCanceled()) return;

        Entity attacker = event.getSource().getEntity();
        if (attacker == null) return;

        影响记录工具.尝试记录伤害(attacker, event.getEntity(), event.getAmount());
    }

    /**
     * 回放期间：记录击杀到影响记录（时间删除结算用）
     */
    @SubscribeEvent
    public static void 记录击杀(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;

        Entity killer = event.getSource().getEntity();
        if (killer == null) return;

        影响记录工具.尝试记录击杀(killer, event.getEntity());
    }

}
