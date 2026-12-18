package com.v2t.puellamagi.api.series;

/** 解除前的供能快照。余量归一化，系列只负责解释自身的供能来源。 */
public record 变身供能(double 余量) {
    public static final 变身供能 充足 = new 变身供能(1);
    public static final 变身供能 耗尽 = new 变身供能(0);

    public boolean 能维持() { return 余量 > 0; }

    /** 低于临界余量取完整冷却，再向上用等宽区间过渡到普通冷却。 */
    public int 再变身秒数(int normal, int exhausted, int criticalPercent) {
        int longest = Math.max(normal, exhausted);
        if (!能维持()) return longest;
        if (criticalPercent <= 0) return normal;
        double ratio = Math.clamp(余量 * 100 / criticalPercent - 1, 0, 1);
        return normal + (int)Math.round((longest - normal) * (1 - ratio));
    }
}
