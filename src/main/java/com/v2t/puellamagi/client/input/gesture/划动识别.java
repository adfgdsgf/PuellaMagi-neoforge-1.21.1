package com.v2t.puellamagi.client.input.gesture;

import com.v2t.puellamagi.api.input.划动;
import net.minecraft.util.Mth;

import java.util.Optional;

/** 识别一笔。用真实停顿时长分笔，低帧率下单帧完成的甩动也可成立。 */
public final class 划动识别 {
    private final float 最小幅度;
    private final double 静止速度, 停顿秒;
    private 划动 当前;
    private double 停顿;

    public 划动识别(float minAngle, double idleSpeed, double pause) {
        最小幅度 = minAngle;
        静止速度 = idleSpeed;
        停顿秒 = pause;
    }

    public Optional<划动> 采样(float yaw, float pitch, 指向移动 delta) {
        if (!delta.有效()) return Optional.empty();
        if (delta.角速度() <= 静止速度) {
            if (当前 != null && (停顿 += delta.秒()) >= 停顿秒) return 结束();
            return Optional.empty();
        }
        停顿 = 0;
        float x = 当前 == null ? Mth.wrapDegrees(yaw - (float) delta.横移()) : 当前.起始偏航();
        float y = 当前 == null ? pitch - (float) delta.纵移() : 当前.起始俯仰();
        当前 = new 划动(x, y, Mth.wrapDegrees(yaw), pitch);
        return Optional.empty();
    }

    public Optional<划动> 结束() {
        var result = 当前;
        当前 = null;
        停顿 = 0;
        return Optional.ofNullable(result).filter(s -> s.有效() && s.幅度() >= 最小幅度);
    }
}
