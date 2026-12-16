// 文件路径: src/main/java/com/v2t/puellamagi/api/access/I受伤冷却访问.java

package com.v2t.puellamagi.api.access;

/**
 * 受伤冷却（无敌帧）字段访问接口
 *
 * <h2>为什么需要它</h2>
 * 原版的"无敌帧"由两个字段共同表达，而其中 {@code lastHurt} 是 {@code protected}：
 * <ul>
 *     <li>{@code invulnerableTime}（public，在 Entity 上）——还剩多少 tick 处于受伤冷却；</li>
 *     <li>{@code lastHurt}（<b>protected</b>，在 LivingEntity 上）——本次冷却窗口内
 *         已经吃下的最大伤害值。</li>
 * </ul>
 *
 * <p>原版 {@code LivingEntity.hurt} 的判定是：冷却中且新伤害<b>不超过</b> {@code lastHurt} 时
 * 整发忽略；超过时只结算<b>差额</b>。任何想在 {@code LivingAttackEvent} 阶段
 * <b>提前吃掉伤害</b>的系统（如力场护盾）都必须自己复刻这条规则，否则会把
 * 原版本来会忽略的重叠伤害也算成一次真实命中。故需要读到 {@code lastHurt}。</p>
 *
 * <p>单独一个接口而不是并进 {@code ILivingEntityAccess}：那个接口服务于回放系统
 * （lerp、动画、物品使用），与战斗判定无关。混在一起会让两个互不相干的关注点
 * 共享一份越来越长的契约，改动时互相牵连。</p>
 */
public interface I受伤冷却访问 {

    /**
     * 本次受伤冷却窗口内已吃下的最大伤害（原版 {@code LivingEntity.lastHurt}）。
     *
     * <p>冷却结束后原版并不清零它，故<b>只在 {@code invulnerableTime > 10} 时才有意义</b>——
     * 这正是原版判定的前置条件，调用方必须同样先判冷却再看本值。</p>
     */
    float puellamagi$getLastHurt();

    /**
     * 写入 {@code lastHurt}。
     *
     * <p>供"提前吃掉伤害"的系统在短路原版流程后<b>自行维护</b>这个状态：
     * 原版设置它的那段代码已经不会执行了，不写回则冷却窗口内的后续伤害
     * 会被当成全新的命中。</p>
     */
    void puellamagi$setLastHurt(float value);
}
