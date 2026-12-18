package com.v2t.puellamagi.foundation.measurement;

/**
 * 同刻的正向贡献先相加，再按同一时钟采样。保留空刻，不保存逐帧历史。
 * 变化量只比较窗口内相邻样本，不猜测窗口开始前的值。
 */
public final class 逐刻统计 {
    public record 读数(int 刻数, int 有效刻, int 连续最长, double 合计, double 峰值, double 变化量) {
        public double 平均() { return 刻数 == 0 ? 0 : 合计 / 刻数; }
    }

    private int ticks, active, streak, longest;
    private double pending, total, peak, previous, variation;

    public void 计入(double value) {
        if (value > 0 && Double.isFinite(value)) pending += value;
    }

    /** 同一份状态的多次读数不相加，取本刻出现过的最大值。 */
    public void 取高(double value) {
        if (value > pending && Double.isFinite(value)) pending = value;
    }

    public void 结算() {
        if (ticks > 0) variation += Math.abs(pending - previous);
        ticks++;
        if (pending > 0) {
            active++;
            longest = Math.max(longest, ++streak);
        } else streak = 0;
        total += pending;
        peak = Math.max(peak, pending);
        previous = pending;
        pending = 0;
    }

    public int 刻数() { return ticks; }
    public 读数 读取() { return new 读数(ticks, active, longest, total, peak, variation); }
}
