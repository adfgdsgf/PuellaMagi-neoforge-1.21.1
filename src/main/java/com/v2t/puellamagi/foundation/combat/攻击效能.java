package com.v2t.puellamagi.foundation.combat;

/**
 * 单次受击按实际交付量折算为普通攻击的份数。伤害随份数连续变化，
 * 不能拆分的物品回调才累计余数。同一件武器的所有技能、受体共用一只时钟。
 */
public final class 攻击效能 {
    private double 余量;
    private double 可用刻 = Double.NEGATIVE_INFINITY;

    public double 进度() { return 余量; }

    public record 结算(double 加成, boolean 触发, double 剩余, double 下次) {}

    // 物品属性通常由 float 修饰符相加得到。接近完整一击时消除来源精度和累计误差，
    // 同时归整减去整份后的余量，避免下一轮再次携带上次的尾差。
    private static double 整份边界(double 值) {
        double 整数 = Math.rint(值);
        return 整数 >= 1 && Math.abs(值 - 整数) <= 2 * Math.ulp((float)整数) ? 整数 : 值;
    }

    public 结算 试算(long 时刻, double 等效秒数, double 攻速, double 每击增量, int 每秒刻数) {
        double 份数 = 等效秒数 * 攻速;
        if (!(份数 > 0) || !Double.isFinite(份数) || !Double.isFinite(每击增量)) {
            return new 结算(0, false, 余量, 可用刻);
        }
        double 总量 = 整份边界(余量 + 份数);
        boolean 足额 = 总量 >= 1;
        boolean 触发 = 足额 && 时刻 >= 可用刻;
        // 满额时最多备好一次。一次大范围命中不能排队攒下一串完整回调。
        double 剩余 = 触发 ? 总量 - Math.floor(总量) : Math.min(1, 总量);
        double 下次 = 触发 ? 时刻 + 整份边界(每秒刻数 / 攻速) : 可用刻;
        return new 结算(Math.max(0, 每击增量) * 份数, 触发, 剩余, 下次);
    }

    /** 取消或免疫的命中没有送达，不提交。 */
    public void 提交(结算 本次) {
        余量 = 本次.剩余();
        可用刻 = 本次.下次();
    }
}
