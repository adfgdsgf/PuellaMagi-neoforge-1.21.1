package com.v2t.puellamagi.client.input.gesture;

/** 按时间累计纵向移动。起手过滤抖动，过阈值后保留细微调整；每次消费只返回本段的有符号速度。 */
public final class 拖动轴 {
    private final double 起步角, 满速;
    private boolean 已开始;
    private double 累积, 时长;

    public 拖动轴(double start, double maxSpeed) {
        起步角 = start;
        满速 = maxSpeed;
    }

    public void 采样(指向移动 delta) {
        if (!delta.有效()) return;
        累积 += delta.纵移();
        时长 += delta.秒();
        if (!已开始 && Math.abs(累积) > 起步角) {
            已开始 = true;
            累积 -= Math.copySign(起步角, 累积);
        }
    }

    public float 取速度(double interval) {
        double duration = Math.max(interval, 时长);
        时长 = 0;
        if (!已开始 || duration <= 0) return 0;
        float speed = (float) Math.clamp(累积 / duration / 满速, -1, 1);
        累积 = 0;
        return speed;
    }
}
