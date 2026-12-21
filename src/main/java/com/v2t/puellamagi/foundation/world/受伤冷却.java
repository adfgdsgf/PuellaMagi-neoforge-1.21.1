package com.v2t.puellamagi.foundation.world;

import net.minecraft.world.entity.LivingEntity;

/** 完全拦截时复用原版受伤窗口。 */
public final class 受伤冷却 {
    private 受伤冷却() {}
    /** 1.21.1 LivingEntity.hurt 直接比较 invulnerableTime > 10.0F。 */
    public static final int 窗口 = 10;

    public static boolean 等待中(LivingEntity 目标,net.minecraft.world.damagesource.DamageSource 来源) {
        return 目标.invulnerableTime>窗口 && !来源.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN);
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
    public static float 求应结算伤害(LivingEntity target,
                                      net.minecraft.world.damagesource.DamageSource 来源,
                                      float 原始伤害) {
        // 声明可穿透受伤冷却 → 与原版一致地逐次全额结算（着火直伤、魔法伤害等）
        if (来源.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN)) {
            return 原始伤害;
        }
        // 不在冷却窗口内 → 全额
        if (target.invulnerableTime <= 窗口) {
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
    public static void 施加受伤冷却(LivingEntity target,
                                     net.minecraft.world.damagesource.DamageSource 来源,
                                     float 已结算伤害) {
        if (来源.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN)) {
            return;
        }
        // 冷却窗口内的后续伤害只补差额，故 lastHurt 记"窗口内见过的最大值"
        float 上次伤害 = (target instanceof com.v2t.puellamagi.api.access.I受伤冷却访问 访问)
                ? 访问.puellamagi$getLastHurt()
                : 0f;
        float 新值 = (target.invulnerableTime > 窗口)
                ? Math.max(上次伤害, 已结算伤害)
                : 已结算伤害;

        if (target instanceof com.v2t.puellamagi.api.access.I受伤冷却访问 访问) {
            访问.puellamagi$setLastHurt(新值);
        }
        target.invulnerableTime = target.invulnerableDuration; // 与原版 hurt 的取值一致
    }

}
