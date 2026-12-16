package com.v2t.puellamagi.system.adaptation;

import java.util.ArrayDeque;
import java.util.Deque;

/** 单个现象的滑动一秒伤害窗口；不跨现象共享。 */
public final class 现象DPS记录 {
    private static final long 窗口长度毫秒 = 1000L;
    private final Deque<伤害样本> 样本 = new ArrayDeque<>();
    private double 最高DPS;

    public void 记录(long 时间毫秒, double 伤害) {
        if (伤害 < 0.0D || !Double.isFinite(伤害)) throw new IllegalArgumentException("伤害无效");
        清理(时间毫秒);
        样本.addLast(new 伤害样本(时间毫秒, 伤害));
        最高DPS = Math.max(最高DPS, 当前窗口总量());
    }

    public double 获取最高DPS() { return 最高DPS; }

    public void 清空() {
        样本.clear();
        最高DPS = 0.0D;
    }

    private void 清理(long 当前时间毫秒) {
        while (!样本.isEmpty() && 当前时间毫秒 - 样本.peekFirst().时间毫秒 >= 窗口长度毫秒) {
            样本.removeFirst();
        }
    }

    private double 当前窗口总量() {
        return 样本.stream().mapToDouble(伤害样本 -> 伤害样本.伤害).sum();
    }

    private record 伤害样本(long 时间毫秒, double 伤害) {}
}
