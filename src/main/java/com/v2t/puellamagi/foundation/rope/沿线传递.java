package com.v2t.puellamagi.foundation.rope;

import java.util.ArrayDeque;

/** 有限速传递的操纵信号。每步按当时的线长推进相对里程，伸缩不会让后发信号超车。 */
public final class 沿线传递<T> {
    private record 波<T>(double 到达里程, T 内容) {}
    private final ArrayDeque<波<T>> 在途 = new ArrayDeque<>();
    private double 里程;

    public void 送入(T signal) { 在途.addLast(new 波<>(里程 + 1, signal)); }

    /** 用均匀弹性线的轴向波速 sqrt(EA/μ) 近似操纵信号速度，按格/刻计。 */
    public void 推进(double length, double axialRigidity, double linearMass) {
        if (在途.isEmpty()) return;
        里程 += length <= 0 ? 1 : Math.min(1, Math.sqrt(axialRigidity / linearMass) / length);
    }

    public T 取出() {
        if (在途.isEmpty() || 在途.getFirst().到达里程 > 里程) return null;
        T signal = 在途.removeFirst().内容;
        if (在途.isEmpty()) 里程 = 0;
        return signal;
    }

    public boolean 有信号() { return !在途.isEmpty(); }

    public void 清空() {
        在途.clear();
        里程 = 0;
    }
}
