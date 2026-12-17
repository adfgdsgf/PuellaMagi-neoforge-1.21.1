package com.v2t.puellamagi.foundation.world;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * 致命伤害判定 —— 「这一击本来会要命」这个概念的<b>唯一判据处</b>
 *
 * <h3>为什么需要给这个概念立个名字</h3>
 * <p>「致命伤害」是一个<b>伞形概念</b>，它底下有两个互斥的子类，取决于<b>之后</b>发生什么：</p>
 * <ul>
 *   <li><b>致命伤害 + 不死</b>：被灵魂宝石接住 → 转为假死，人还在。</li>
 *   <li><b>致命伤害 + 会死</b>：虚空 / {@code /kill} 这类绕过一切保护的 → 真死。</li>
 * </ul>
 *
 * <p>此前代码里<b>只有这两个子类各自的判断</b>，那个共同的父概念没有名字，
 * 于是「致命伤害发生了」这件事无法在任何单一位置表达。想在这一刻挂钩子，
 * 就只能在两个子类分支各挂一次——那正是硬编码。本类把父概念立出来，
 * 让所有关心「本来会要命」的功能都问同一处。</p>
 *
 * <h3>判据为什么是「血量已归零」而不是「预测伤害量」</h3>
 * <p>在 {@code hurt} 的入口拿到的伤害量是<b>未经护甲/吸收削减的原始值</b>，
 * 拿它跟当前血量比会误判（穿着钻石甲被大伤害打中，原始值超过血量但实际不致命）。
 * 而在 {@code hurt} <b>返回后</b>看血量，得到的是<b>结算完的事实</b>：血到 0 就是这一击要了命。</p>
 *
 * <p>更关键的是：两个子类在这一刻<b>是收敛的</b>——虚空/{@code /kill} 同样会把血打到 0，
 * 假死也是在血归零后才介入。所以「血量归零」正是那个父概念的真值判据，
 * 一处判断同时覆盖两支，无需区分伤害类型。</p>
 *
 * <h3>与假死系统的关系：无关</h3>
 * <p>本类<b>不关心</b>受害者之后是真死还是假死，也不改变任何伤害/死亡流程——
 * 只回答「刚才那一下是否致命」。判定与后果彻底解耦：假死系统按它自己的规则走，
 * 别的功能（如预知的致命伤回溯）按自己的规则走，两条线互不干涉。</p>
 */
public final class 致命伤害判定 {

    private 致命伤害判定() {}

    public static boolean 绕过无敌(DamageSource source) {
        return source != null && source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    /**
     * 刚结算完的这一击是否致命
     *
     * <p>调用时机必须是<b>伤害结算之后</b>（如 {@code hurt} 的 RETURN），
     * 此时血量已是最终值，判定即事实。在结算前调用会得到错误结论。</p>
     *
     * @param 受害者 刚受伤的实体
     * @return true = 这一击把对方打到了 0 血（无论之后真死还是被保护住）
     */
    public static boolean 已发生致命伤害(LivingEntity 受害者) {
        return 受害者 != null && 受害者.getHealth() <= 0;
    }
}
