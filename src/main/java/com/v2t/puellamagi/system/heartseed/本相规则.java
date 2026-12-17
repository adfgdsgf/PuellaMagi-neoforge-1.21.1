package com.v2t.puellamagi.system.heartseed;

/** 命中判定和事后修复分开结算。修复耗尽魔力不会追溯改变已经结算的伤害。 */
public final class 本相规则 {
    private 本相规则() {}

    public static float 受创后(float integrity, float damage, boolean exhausted, boolean direct) {
        if (!exhausted && !direct) return integrity;
        return Math.max(0, integrity - Math.max(0, damage));
    }

    public record 修复量(float 生命, float 魔力) {}

    public static 修复量 计算修复(float missing, float rate, float price, float mana) {
        float heal = Math.max(0, Math.min(missing, rate));
        float cost = Math.min(heal * price, Math.max(0, mana));
        return new 修复量(price > 0 ? Math.min(heal, cost / price) : heal, cost);
    }
}
